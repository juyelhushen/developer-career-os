package com.developercareeros.api.resume.storage;

import com.developercareeros.api.resume.domain.DocumentStorageObject;
import com.developercareeros.api.resume.domain.StorageObjectState;
import com.developercareeros.api.resume.repository.DocumentStorageObjectRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentFileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;

@Service
public class ResumeObjectReconciliationService {
    private static final Logger logger =
            LoggerFactory.getLogger(ResumeObjectReconciliationService.class);

    private final DocumentStorageObjectRepository storageObjects;
    private final ResumeDocumentFileRepository documentFiles;
    private final DocumentStorageService storage;
    private final StorageProperties properties;
    private final TransactionTemplate transactionTemplate;

    public ResumeObjectReconciliationService(
            DocumentStorageObjectRepository storageObjects,
            ResumeDocumentFileRepository documentFiles,
            DocumentStorageService storage,
            StorageProperties properties
    ) {
        this.storageObjects = storageObjects;
        this.documentFiles = documentFiles;
        this.storage = storage;
        this.properties = properties;
        this.transactionTemplate = null;
    }

    @Autowired
    public ResumeObjectReconciliationService(
            DocumentStorageObjectRepository storageObjects,
            ResumeDocumentFileRepository documentFiles,
            DocumentStorageService storage,
            StorageProperties properties,
            PlatformTransactionManager transactionManager
    ) {
        this.storageObjects = storageObjects;
        this.documentFiles = documentFiles;
        this.storage = storage;
        this.properties = properties;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(
            fixedDelayString = "${app.resume.storage.reconciliation-delay:1h}",
            initialDelayString = "${app.resume.storage.reconciliation-delay:1h}"
    )
    public void scheduledReconciliation() {
        if (!properties.isReconciliationEnabled()) return;
        reconcileOrphans(Instant.now());
    }

    public ReconciliationResult reconcileOrphans(Instant now) {
        int claimed = claimExpiredOrphans(now);
        int deleted = deleteClaimedObjects();
        return new ReconciliationResult(deleted, claimed);
    }

    public int claimExpiredOrphans(Instant now) {
        if (transactionTemplate != null) {
            Integer claimed = transactionTemplate.execute(status -> claimExpiredOrphansInTransaction(now));
            return claimed == null ? 0 : claimed;
        }
        return claimExpiredOrphansInTransaction(now);
    }

    private int claimExpiredOrphansInTransaction(Instant now) {
        if (now == null) throw new IllegalArgumentException("Reconciliation time is required.");
        Duration grace = properties.getOrphanGracePeriod();
        if (grace == null || grace.isNegative()) {
            throw new IllegalArgumentException("Orphan grace period must not be negative.");
        }
        Instant cutoff = now.minus(grace);
        int claimed = 0;
        for (DocumentStorageObject candidate :
                storageObjects.findReconciliationCandidates(
                        cutoff,
                        EnumSet.of(StorageObjectState.STAGED, StorageObjectState.AVAILABLE)
                )) {
            DocumentStorageObject object =
                    storageObjects.findByIdForUpdate(candidate.getId()).orElse(null);
            if (object == null || object.getCreatedAt() == null
                    || object.getCreatedAt().isAfter(cutoff)) {
                continue;
            }
            if (object.getState() == StorageObjectState.DELETE_PENDING
                    || object.getState() == StorageObjectState.DELETED) {
                continue;
            }
            if (documentFiles.existsByStorageObjectId(object.getId())) {
                continue;
            }
            object.markDeletePending();
            storageObjects.saveAndFlush(object);
            claimed++;
        }
        return claimed;
    }

    public int deleteClaimedObjects() {
        int deleted = 0;
        for (DocumentStorageObject candidate :
                storageObjects.findByState(StorageObjectState.DELETE_PENDING)) {
            try {
                storage.delete(candidate.getStorageKey());
                markDeleted(candidate.getId());
                deleted++;
            } catch (RuntimeException exception) {
                logger.warn("Could not delete orphaned resume storage object {}.",
                        candidate.getId());
            }
        }
        return deleted;
    }

    public void markDeleted(UUID storageObjectId) {
        if (transactionTemplate != null) {
            transactionTemplate.executeWithoutResult(status ->
                    markDeletedInTransaction(storageObjectId));
            return;
        }
        markDeletedInTransaction(storageObjectId);
    }

    private void markDeletedInTransaction(UUID storageObjectId) {
        DocumentStorageObject object =
                storageObjects.findByIdForUpdate(storageObjectId).orElse(null);
        if (object == null) return;
        if (object.getState() != StorageObjectState.DELETED) {
            object.markDeleted();
            storageObjects.saveAndFlush(object);
        }
    }

    public record ReconciliationResult(int deleted, int claimed) {
    }
}
