package com.developercareeros.api.resume.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.common.exception.ResourceNotFoundException;
import com.developercareeros.api.resume.domain.DocumentStorageObject;
import com.developercareeros.api.resume.domain.ResumeDocument;
import com.developercareeros.api.resume.domain.ResumeDocumentFile;
import com.developercareeros.api.resume.domain.ResumeExtraction;
import com.developercareeros.api.resume.domain.ResumeExtractionStatus;
import com.developercareeros.api.resume.domain.ResumeFileFormat;
import com.developercareeros.api.resume.domain.ResumeKind;
import com.developercareeros.api.resume.domain.ResumeLifecycleState;
import com.developercareeros.api.resume.domain.StorageObjectState;
import com.developercareeros.api.resume.dto.ResumeExtractedContentResponse;
import com.developercareeros.api.resume.dto.ResumeExtractionResponse;
import com.developercareeros.api.resume.dto.ResumeExtractionUpdateRequest;
import com.developercareeros.api.resume.dto.ResumeStructuredContent;
import com.developercareeros.api.resume.dto.ResumeTextSection;
import com.developercareeros.api.resume.extraction.PdfBoxResumeTextExtractor;
import com.developercareeros.api.resume.extraction.PoiResumeTextExtractor;
import com.developercareeros.api.resume.extraction.ResumeStructuredExtractor;
import com.developercareeros.api.resume.extraction.ResumeTextExtraction;
import com.developercareeros.api.resume.repository.DocumentStorageObjectRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentFileRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentRepository;
import com.developercareeros.api.resume.repository.ResumeExtractionRepository;
import com.developercareeros.api.resume.storage.DocumentStorageService;
import jakarta.persistence.OptimisticLockException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Lazy;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;
import java.time.Duration;
import java.time.Instant;

@Service
public class ResumeExtractionService {
    public static final int SCHEMA_VERSION = 1;
    private static final Duration PROCESSING_STALE_AFTER = Duration.ofMinutes(30);

    private final ResumeDocumentRepository documents;
    private final ResumeDocumentFileRepository files;
    private final DocumentStorageObjectRepository storageObjects;
    private final ResumeExtractionRepository extractions;
    private final DocumentStorageService storage;
    private final PdfBoxResumeTextExtractor pdfExtractor;
    private final PoiResumeTextExtractor poiExtractor;
    private final ResumeStructuredExtractor structuredExtractor;
    private final ObjectMapper objectMapper;
    private final ResumeExtractionService self;

    public ResumeExtractionService(
            ResumeDocumentRepository documents,
            ResumeDocumentFileRepository files,
            DocumentStorageObjectRepository storageObjects,
            ResumeExtractionRepository extractions,
            DocumentStorageService storage,
            PdfBoxResumeTextExtractor pdfExtractor,
            PoiResumeTextExtractor poiExtractor,
            ResumeStructuredExtractor structuredExtractor,
            ObjectMapper objectMapper
    ) {
        this.documents = documents;
        this.files = files;
        this.storageObjects = storageObjects;
        this.extractions = extractions;
        this.storage = storage;
        this.pdfExtractor = pdfExtractor;
        this.poiExtractor = poiExtractor;
        this.structuredExtractor = structuredExtractor;
        this.objectMapper = objectMapper;
        this.self = null;
    }

    @Autowired
    public ResumeExtractionService(
            ResumeDocumentRepository documents,
            ResumeDocumentFileRepository files,
            DocumentStorageObjectRepository storageObjects,
            ResumeExtractionRepository extractions,
            DocumentStorageService storage,
            PdfBoxResumeTextExtractor pdfExtractor,
            PoiResumeTextExtractor poiExtractor,
            ResumeStructuredExtractor structuredExtractor,
            ObjectMapper objectMapper,
            @Lazy ResumeExtractionService self
    ) {
        this.documents = documents;
        this.files = files;
        this.storageObjects = storageObjects;
        this.extractions = extractions;
        this.storage = storage;
        this.pdfExtractor = pdfExtractor;
        this.poiExtractor = poiExtractor;
        this.structuredExtractor = structuredExtractor;
        this.objectMapper = objectMapper;
        this.self = self;
    }

    @Transactional
    public ResumeExtractionResponse start(UUID userId, UUID resumeDocumentId) {
        ResumeDocument document = eligibleDocument(userId, resumeDocumentId);
        ResumeDocumentFile file = files.findByResumeDocumentIdAndUserIdAndKind(
                        resumeDocumentId, userId, ResumeKind.ORIGINAL)
                .orElseThrow(() -> new ResourceNotFoundException("Resume file not found."));
        DocumentStorageObject object = storageObjects.findForUpdate(
                        file.getStorageObjectId(), userId, com.developercareeros.api.resume.domain.StoragePurpose.ORIGINAL_UPLOAD)
                .orElseThrow(() -> new ResourceNotFoundException("Resume storage object not found."));
        if (object.getState() != StorageObjectState.AVAILABLE
                || !storage.exists(object.getStorageKey())) {
            throw new ResourceNotFoundException("Resume content is unavailable.");
        }

        ResumeExtraction extraction = extractions
                .findByResumeDocumentIdAndUserId(resumeDocumentId, userId)
                .orElseGet(() -> new ResumeExtraction(
                        userId,
                        resumeDocumentId,
                        object.getSha256(),
                        object.getSizeBytes(),
                        SCHEMA_VERSION
                ));

        boolean sourceChanged = !object.getSha256().equals(extraction.getSourceSha256())
                || object.getSizeBytes() != extraction.getSourceSizeBytes();
        if (sourceChanged) {
            extraction.resetForSource(
                    resumeDocumentId,
                    object.getSha256(),
                    object.getSizeBytes(),
                    SCHEMA_VERSION
            );
        } else if (extraction.getStatus() == ResumeExtractionStatus.COMPLETED) {
            extractions.saveAndFlush(extraction);
            return response(extraction);
        } else if (extraction.getStatus() == ResumeExtractionStatus.PROCESSING) {
            Instant lastAttempt = extraction.getLastAttemptAt();
            if (lastAttempt == null
                    || lastAttempt.isBefore(Instant.now().minus(PROCESSING_STALE_AFTER))) {
                extraction.markRetryPending();
            } else {
                extractions.saveAndFlush(extraction);
                return response(extraction);
            }
        } else {
            extraction.markRetryPending();
        }

        extractions.saveAndFlush(extraction);
        if (self != null) {
            self.processAsync(resumeDocumentId, userId);
        }
        return response(extraction);
    }

    @Transactional(readOnly = true)
    public ResumeExtractionResponse status(UUID userId, UUID resumeDocumentId) {
        eligibleDocument(userId, resumeDocumentId);
        ResumeExtraction extraction = ownedExtraction(userId, resumeDocumentId);
        return response(extraction);
    }

    @Transactional(readOnly = true)
    public ResumeExtractedContentResponse content(UUID userId, UUID resumeDocumentId) {
        eligibleDocument(userId, resumeDocumentId);
        ResumeExtraction extraction = ownedExtraction(userId, resumeDocumentId);
        ResumeStructuredContent structured = parseStructured(extraction.getStructuredContent());
        List<ResumeTextSection> sections = parseSections(extraction.getTextSections());
        return new ResumeExtractedContentResponse(
                response(extraction),
                extraction.getRawText(),
                sections,
                structured
        );
    }

    @Transactional
    public ResumeExtractedContentResponse updateDraft(
            UUID userId,
            UUID resumeDocumentId,
            ResumeExtractionUpdateRequest request
    ) {
        eligibleDocument(userId, resumeDocumentId);
        ResumeExtraction extraction = extractions
                .findByDocumentAndUserForUpdate(resumeDocumentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume extraction not found."));
        if (extraction.getVersion() != request.expectedVersion()) {
            throw new OptimisticLockException("Extraction version mismatch");
        }
        if (extraction.getStatus() == ResumeExtractionStatus.PROCESSING
                || extraction.getStatus() == ResumeExtractionStatus.PENDING) {
            throw new BusinessException(
                    "EXTRACTION_NOT_READY",
                    "The extracted draft is not ready to confirm or edit."
            );
        }
        if (extraction.getStatus() != ResumeExtractionStatus.COMPLETED) {
            throw new BusinessException(
                    "EXTRACTION_UNAVAILABLE",
                    "Only completed extraction drafts can be confirmed or corrected."
            );
        }
        String structuredJson = writeJson(request.structuredContent());
        extraction.updateDraft(structuredJson, request.confirmed());
        extractions.saveAndFlush(extraction);
        List<ResumeTextSection> sections = parseSections(extraction.getTextSections());
        return new ResumeExtractedContentResponse(
                response(extraction),
                extraction.getRawText(),
                sections,
                request.structuredContent()
        );
    }

    @Async("resumeExtractionExecutor")
    @Transactional
    public void processAsync(UUID resumeDocumentId, UUID userId) {
        process(resumeDocumentId, userId);
    }

    @Transactional
    public void process(UUID resumeDocumentId, UUID userId) {
        ResumeExtraction extraction = extractions
                .findByDocumentAndUserForUpdate(resumeDocumentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume extraction not found."));
        if (extraction.getStatus() == ResumeExtractionStatus.COMPLETED
                || extraction.getStatus() == ResumeExtractionStatus.PROCESSING) {
            return;
        }
        extraction.beginProcessing();
        extractions.saveAndFlush(extraction);

        try {
            ResumeDocument document = eligibleDocument(userId, resumeDocumentId);
            ResumeDocumentFile file = files.findByResumeDocumentIdAndUserIdAndKind(
                            resumeDocumentId, userId, ResumeKind.ORIGINAL)
                    .orElseThrow(() -> new ResourceNotFoundException("Resume file not found."));
            DocumentStorageObject object = storageObjects.findForUpdate(
                            file.getStorageObjectId(), userId,
                            com.developercareeros.api.resume.domain.StoragePurpose.ORIGINAL_UPLOAD)
                    .orElseThrow(() -> new ResourceNotFoundException("Resume storage object not found."));
            if (object.getState() != StorageObjectState.AVAILABLE) {
                throw new IllegalStateException("Resume storage object is not available.");
            }
            byte[] bytes = storage.retrieveVerified(
                    object.getStorageKey(),
                    object.getSizeBytes(),
                    object.getSha256()
            );
            ResumeTextExtraction extracted = file.getFormat() == ResumeFileFormat.PDF
                    ? pdfExtractor.extract(ResumeFileFormat.PDF, bytes)
                    : poiExtractor.extract(ResumeFileFormat.DOCX, bytes);

            if (extracted.rawText() == null
                    || extracted.rawText().trim().isEmpty()
                    || (file.getFormat() == ResumeFileFormat.PDF
                        && extracted.rawText().length() < Math.max(200,
                            extracted.pageOrParagraphCount() * 50))) {
                extractions.saveAndFlush(extraction);
                String sectionsJson = writeJson(extracted.sections());
                extraction.requireOcr(extracted.rawText(), sectionsJson);
                extractions.saveAndFlush(extraction);
                return;
            }

            ResumeStructuredContent structured =
                    structuredExtractor.extract(extracted.rawText());
            String sectionsJson = writeJson(extracted.sections());
            String structuredJson = writeJson(structured);
            extraction.complete(extracted.rawText(), sectionsJson, structuredJson);
            extractions.saveAndFlush(extraction);
        } catch (Exception exception) {
            extraction.fail(
                    "EXTRACTION_FAILED",
                    exception.getMessage()
            );
            extractions.saveAndFlush(extraction);
        }
    }

    private ResumeDocument eligibleDocument(UUID userId, UUID resumeDocumentId) {
        ResumeDocument document = documents.findByIdAndUserIdAndKind(
                        resumeDocumentId, userId, ResumeKind.ORIGINAL)
                .orElseThrow(() -> new ResourceNotFoundException("Resume document not found."));
        if (document.getLifecycleState() != ResumeLifecycleState.STAGED
                && document.getLifecycleState() != ResumeLifecycleState.AVAILABLE) {
            throw new ResourceNotFoundException("Resume document is not eligible for extraction.");
        }
        return document;
    }

    private ResumeExtraction ownedExtraction(UUID userId, UUID resumeDocumentId) {
        return extractions.findByResumeDocumentIdAndUserId(resumeDocumentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume extraction not found."));
    }

    private ResumeExtractionResponse response(ResumeExtraction extraction) {
        return new ResumeExtractionResponse(
                extraction.getId(),
                extraction.getResumeDocumentId(),
                extraction.getStatus().name(),
                extraction.getSchemaVersion(),
                extraction.getSourceSha256(),
                extraction.getSourceSizeBytes(),
                extraction.getAttempts(),
                extraction.isConfirmed(),
                extraction.getConfirmedAt(),
                extraction.getLastAttemptAt(),
                extraction.getFailureCode(),
                extraction.getFailureMessage(),
                extraction.getCreatedAt(),
                extraction.getUpdatedAt()
        );
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize extraction content.", exception);
        }
    }

    private ResumeStructuredContent parseStructured(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readValue(json, ResumeStructuredContent.class);
        } catch (JsonProcessingException exception) {
            return null;
        }
    }

    private List<ResumeTextSection> parseSections(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return List.of(objectMapper.readValue(
                    json,
                    ResumeTextSection[].class
            ));
        } catch (JsonProcessingException exception) {
            return List.of();
        }
    }
}
