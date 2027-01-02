package com.developercareeros.api.resume.service;

import com.developercareeros.api.common.exception.ResourceNotFoundException;
import com.developercareeros.api.identity.repository.IdentityUserRepository;
import com.developercareeros.api.resume.domain.CurrentResumeSlot;
import com.developercareeros.api.resume.domain.DocumentStorageObject;
import com.developercareeros.api.resume.domain.ResumeDocument;
import com.developercareeros.api.resume.domain.ResumeDocumentArtifactSet;
import com.developercareeros.api.resume.domain.ResumeDocumentFile;
import com.developercareeros.api.resume.domain.ResumeFileRole;
import com.developercareeros.api.resume.domain.ResumeKind;
import com.developercareeros.api.resume.domain.ResumeLifecycleState;
import com.developercareeros.api.resume.domain.StoragePurpose;
import com.developercareeros.api.resume.domain.StorageObjectState;
import com.developercareeros.api.resume.dto.ResumeDocumentResponse;
import com.developercareeros.api.resume.dto.ResumeDownload;
import com.developercareeros.api.resume.repository.CurrentResumeSlotRepository;
import com.developercareeros.api.resume.repository.DocumentStorageObjectRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentArtifactSetRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentFileRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentRepository;
import com.developercareeros.api.resume.storage.DocumentStorageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;

@Service
public class ResumeManagementService {
    private static final Logger logger = LoggerFactory.getLogger(ResumeManagementService.class);

    private final IdentityUserRepository users;
    private final ResumeDocumentRepository documents;
    private final ResumeDocumentFileRepository files;
    private final ResumeDocumentArtifactSetRepository artifactSets;
    private final CurrentResumeSlotRepository slots;
    private final DocumentStorageObjectRepository storageObjects;
    private final DocumentStorageService storage;
    private final ResumeUploadValidator validator;

    public ResumeManagementService(IdentityUserRepository users,
                                   ResumeDocumentRepository documents,
                                   ResumeDocumentFileRepository files,
                                   ResumeDocumentArtifactSetRepository artifactSets,
                                   CurrentResumeSlotRepository slots,
                                   DocumentStorageObjectRepository storageObjects,
                                   DocumentStorageService storage,
                                   ResumeUploadValidator validator) {
        this.users = users;
        this.documents = documents;
        this.files = files;
        this.artifactSets = artifactSets;
        this.slots = slots;
        this.storageObjects = storageObjects;
        this.storage = storage;
        this.validator = validator;
    }

    @Transactional
    public ResumeDocumentResponse stageOriginal(UUID userId, String filename, byte[] bytes) {
        var validated = validator.validate(filename, bytes);
        users.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        retireManagedStagedOriginals(userId);

        var stored = storage.store(
                new ByteArrayInputStream(validated.bytes()),
                validator.getMaxSizeBytes()
        );
        cleanupOnRollback(stored.storageKey());

        var storageObject = storageObjects.saveAndFlush(new DocumentStorageObject(
                userId,
                stored.storageKey(),
                StoragePurpose.ORIGINAL_UPLOAD,
                stored.sha256(),
                stored.sizeBytes(),
                validated.mediaType()
        ));
        associateAndVerifyStorageObject(
                userId,
                storageObject.getId(),
                StoragePurpose.ORIGINAL_UPLOAD
        );
        var document = documents.saveAndFlush(new ResumeDocument(userId, ResumeKind.ORIGINAL));
        var file = files.saveAndFlush(new ResumeDocumentFile(
                userId,
                document.getId(),
                ResumeKind.ORIGINAL,
                validated.format(),
                ResumeFileRole.ORIGINAL_UPLOAD,
                StoragePurpose.ORIGINAL_UPLOAD,
                storageObject.getId(),
                validated.filename()
        ));
        artifactSets.saveAndFlush(new ResumeDocumentArtifactSet(
                userId, document.getId(), file.getId(), validated.format()
        ));

        slots.findByUserIdAndKind(userId, ResumeKind.ORIGINAL)
                .orElseGet(() -> slots.saveAndFlush(new CurrentResumeSlot(userId, ResumeKind.ORIGINAL)));

        return response(document, file, storageObject);
    }

    private void retireManagedStagedOriginals(UUID userId) {
        var stagedDocuments = documents.findByUserIdAndKindAndLifecycleState(
                userId,
                ResumeKind.ORIGINAL,
                ResumeLifecycleState.STAGED
        );

        for (ResumeDocument stagedDocument : stagedDocuments) {
            var artifactSet = artifactSets.findByResumeDocumentIdAndUserId(
                    stagedDocument.getId(), userId);
            var stagedFiles = files.findAllByResumeDocumentIdAndUserIdAndKind(
                    stagedDocument.getId(), userId, ResumeKind.ORIGINAL);

            for (ResumeDocumentFile stagedFile : stagedFiles) {
                DocumentStorageObject object = storageObjects.findForUpdate(
                                stagedFile.getStorageObjectId(),
                                userId,
                                StoragePurpose.ORIGINAL_UPLOAD)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Staged resume storage object not found."));
                if (object.getState() == StorageObjectState.STAGED
                        || object.getState() == StorageObjectState.AVAILABLE) {
                    object.markDeletePending();
                    storageObjects.saveAndFlush(object);
                }
            }

            artifactSet.ifPresent(artifactSets::delete);
            artifactSets.flush();
            if (!stagedFiles.isEmpty()) {
                files.deleteAll(stagedFiles);
                files.flush();
            }
            documents.delete(stagedDocument);
            documents.flush();
        }
    }

    @Transactional
    void associateAndVerifyStorageObject(UUID userId, UUID storageObjectId,
                                         StoragePurpose purpose) {
        DocumentStorageObject object = storageObjects.findForUpdate(
                        storageObjectId, userId, purpose)
                .orElseThrow(() -> new ResourceNotFoundException("Storage object not found."));
        if (!object.canAssociate()) {
            throw new ResourceNotFoundException("Storage object is not eligible for association.");
        }
        object.markAvailable();
        storageObjects.saveAndFlush(object);
    }

    @Transactional(readOnly = true)
    public ResumeDocumentResponse getCurrentOriginal(UUID userId) {
        CurrentResumeSlot slot = slots.findByUserIdAndKind(userId, ResumeKind.ORIGINAL)
                .orElseThrow(() -> new ResourceNotFoundException("Current original resume not found."));
        if (slot.getCurrentDocumentId() == null) {
            throw new ResourceNotFoundException("Current original resume not found.");
        }
        return currentFile(userId, slot.getCurrentDocumentId()).response();
    }

    @Transactional(readOnly = true)
    public ResumeDownload downloadCurrentOriginal(UUID userId) {
        CurrentResumeSlot slot = slots.findByUserIdAndKind(userId, ResumeKind.ORIGINAL)
                .orElseThrow(() -> new ResourceNotFoundException("Current original resume not found."));
        if (slot.getCurrentDocumentId() == null) {
            throw new ResourceNotFoundException("Current original resume not found.");
        }
        var current = currentFile(userId, slot.getCurrentDocumentId());
        byte[] content;
        try {
            content = storage.retrieveVerified(
                    current.storageObject().getStorageKey(),
                    current.storageObject().getSizeBytes(),
                    current.storageObject().getSha256()
            );
        } catch (RuntimeException exception) {
            throw new ResourceNotFoundException("Current original resume is unavailable.");
        }
        return new ResumeDownload(
                content,
                current.file().getOriginalFilename(),
                current.storageObject().getContentType()
        );
    }

    private CurrentFile currentFile(UUID userId, UUID documentId) {
        ResumeDocument document = documents.findByIdAndUserIdAndKind(documentId, userId, ResumeKind.ORIGINAL)
                .orElseThrow(() -> new ResourceNotFoundException("Current original resume not found."));
        if (document.getLifecycleState() != ResumeLifecycleState.AVAILABLE) {
            throw new ResourceNotFoundException("Current original resume not found.");
        }
        ResumeDocumentFile file = files.findByResumeDocumentIdAndUserIdAndKind(documentId, userId, ResumeKind.ORIGINAL)
                .orElseThrow(() -> new ResourceNotFoundException("Current original resume not found."));
        DocumentStorageObject storageObject = storageObjects.findByIdAndUserId(file.getStorageObjectId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Current original resume not found."));
        if (storageObject.getState() != StorageObjectState.AVAILABLE
                || !storage.exists(storageObject.getStorageKey())) {
            throw new ResourceNotFoundException("Current original resume is unavailable.");
        }
        return new CurrentFile(document, file, storageObject);
    }

    private static ResumeDocumentResponse response(ResumeDocument document, ResumeDocumentFile file,
                                                   DocumentStorageObject storageObject) {
        return new ResumeDocumentResponse(
                document.getId(),
                document.getLifecycleState().name(),
                file.getOriginalFilename(),
                file.getFormat().name(),
                storageObject.getSizeBytes(),
                storageObject.getSha256(),
                file.getCreatedAt()
        );
    }

    void cleanupOnRollback(String storageKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try {
                        storage.delete(storageKey);
                    } catch (RuntimeException exception) {
                        logger.warn("Could not clean up a staged resume object after transaction rollback.");
                    }
                }
            }
        });
    }

    private record CurrentFile(ResumeDocument document, ResumeDocumentFile file,
                               DocumentStorageObject storageObject) {
        ResumeDocumentResponse response() {
            return ResumeManagementService.response(document, file, storageObject);
        }
    }
}
