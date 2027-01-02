package com.developercareeros.api.resume.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "resume_document_artifact_sets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ResumeDocumentArtifactSet {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "resume_document_id", nullable = false, updatable = false)
    private UUID resumeDocumentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12, updatable = false)
    private ResumeKind kind;

    @Column(name = "original_file_id", updatable = false)
    private UUID originalFileId;

    @Enumerated(EnumType.STRING)
    @Column(name = "original_format", length = 8, updatable = false)
    private ResumeFileFormat originalFormat;

    @Column(name = "pdf_file_id", updatable = false)
    private UUID pdfFileId;

    @Enumerated(EnumType.STRING)
    @Column(name = "pdf_format", length = 8, updatable = false)
    private ResumeFileFormat pdfFormat;

    @Column(name = "docx_file_id", updatable = false)
    private UUID docxFileId;

    @Enumerated(EnumType.STRING)
    @Column(name = "docx_format", length = 8, updatable = false)
    private ResumeFileFormat docxFormat;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public ResumeDocumentArtifactSet(UUID userId, UUID resumeDocumentId,
                                     UUID originalFileId, ResumeFileFormat originalFormat) {
        this.userId = userId;
        this.resumeDocumentId = resumeDocumentId;
        this.kind = ResumeKind.ORIGINAL;
        this.originalFileId = originalFileId;
        this.originalFormat = originalFormat;
        this.pdfFormat = ResumeFileFormat.PDF;
        this.docxFormat = ResumeFileFormat.DOCX;
        this.createdAt = Instant.now();
    }

    public ResumeDocumentArtifactSet(UUID userId, UUID resumeDocumentId,
                                     UUID pdfFileId, UUID docxFileId) {
        this.userId = userId;
        this.resumeDocumentId = resumeDocumentId;
        this.kind = ResumeKind.UPDATED;
        this.pdfFileId = pdfFileId;
        this.pdfFormat = ResumeFileFormat.PDF;
        this.docxFileId = docxFileId;
        this.docxFormat = ResumeFileFormat.DOCX;
        this.createdAt = Instant.now();
    }
}
