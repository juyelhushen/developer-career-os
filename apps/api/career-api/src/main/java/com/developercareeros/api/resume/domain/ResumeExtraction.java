package com.developercareeros.api.resume.domain;

import com.developercareeros.api.careerprofile.entity.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "resume_extractions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ResumeExtraction extends AuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "resume_document_id", nullable = false, updatable = false)
    private UUID resumeDocumentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12, updatable = false)
    private ResumeKind kind = ResumeKind.ORIGINAL;

    @Column(name = "source_sha256", nullable = false, length = 64, updatable = false)
    private String sourceSha256;

    @Column(name = "source_size_bytes", nullable = false, updatable = false)
    private long sourceSizeBytes;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ResumeExtractionStatus status = ResumeExtractionStatus.PENDING;

    @Column(name = "raw_text", columnDefinition = "TEXT")
    private String rawText;

    @Column(name = "text_sections", columnDefinition = "TEXT")
    private String textSections;

    @Column(name = "structured_content", columnDefinition = "TEXT")
    private String structuredContent;

    @Column(name = "failure_code", length = 64)
    private String failureCode;

    @Column(name = "failure_message", length = 255)
    private String failureMessage;

    @Column(nullable = false)
    private int attempts;

    @Column(nullable = false)
    private boolean confirmed;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Version
    @Column(nullable = false)
    private long version;

    public ResumeExtraction(UUID userId, UUID resumeDocumentId, String sourceSha256,
                            long sourceSizeBytes, int schemaVersion) {
        this.userId = userId;
        this.resumeDocumentId = resumeDocumentId;
        this.sourceSha256 = sourceSha256;
        this.sourceSizeBytes = sourceSizeBytes;
        this.schemaVersion = schemaVersion;
        this.status = ResumeExtractionStatus.PENDING;
    }

    public void resetForSource(UUID resumeDocumentId, String sourceSha256,
                               long sourceSizeBytes, int schemaVersion) {
        if (!this.resumeDocumentId.equals(resumeDocumentId)) {
            throw new IllegalArgumentException("Extraction belongs to another resume document.");
        }
        this.sourceSha256 = sourceSha256;
        this.sourceSizeBytes = sourceSizeBytes;
        this.schemaVersion = schemaVersion;
        this.status = ResumeExtractionStatus.PENDING;
        this.rawText = null;
        this.textSections = null;
        this.structuredContent = null;
        this.failureCode = null;
        this.failureMessage = null;
        this.confirmed = false;
        this.confirmedAt = null;
    }

    public void beginProcessing() {
        this.status = ResumeExtractionStatus.PROCESSING;
        this.attempts++;
        this.lastAttemptAt = Instant.now();
        this.failureCode = null;
        this.failureMessage = null;
    }

    public void complete(String rawText, String textSections, String structuredContent) {
        this.status = ResumeExtractionStatus.COMPLETED;
        this.rawText = rawText;
        this.textSections = textSections;
        this.structuredContent = structuredContent;
        this.failureCode = null;
        this.failureMessage = null;
    }

    public void requireOcr(String rawText, String textSections) {
        this.status = ResumeExtractionStatus.OCR_REQUIRED;
        this.rawText = rawText;
        this.textSections = textSections;
        this.structuredContent = null;
        this.failureCode = "OCR_REQUIRED";
        this.failureMessage = "The PDF contains insufficient extractable text.";
    }

    public void fail(String code, String message) {
        this.status = ResumeExtractionStatus.FAILED;
        this.failureCode = code;
        this.failureMessage = message == null ? null
                : message.substring(0, Math.min(message.length(), 255));
    }

    public void updateDraft(String structuredContent, boolean confirmed) {
        this.structuredContent = structuredContent;
        this.confirmed = confirmed;
        this.confirmedAt = confirmed ? Instant.now() : null;
    }

    public void markRetryPending() {
        if (this.status != ResumeExtractionStatus.COMPLETED
                && this.status != ResumeExtractionStatus.PROCESSING) {
            this.status = ResumeExtractionStatus.PENDING;
            this.failureCode = null;
            this.failureMessage = null;
        }
    }
}
