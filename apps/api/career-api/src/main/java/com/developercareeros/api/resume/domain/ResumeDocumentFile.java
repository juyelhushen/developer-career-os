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

import java.util.UUID;

@Entity
@Table(name = "resume_document_files")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ResumeDocumentFile extends AuditableEntity {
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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8, updatable = false)
    private ResumeFileFormat format;

    @Enumerated(EnumType.STRING)
    @Column(name = "file_role", nullable = false, length = 20, updatable = false)
    private ResumeFileRole fileRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_purpose", nullable = false, length = 32, updatable = false)
    private StoragePurpose storagePurpose;

    @Column(name = "storage_object_id", nullable = false, updatable = false)
    private UUID storageObjectId;

    @Column(name = "original_filename", nullable = false, length = 255, updatable = false)
    private String originalFilename;

    @Version
    @Column(nullable = false)
    private long version;

    public ResumeDocumentFile(UUID userId, UUID resumeDocumentId, ResumeKind kind,
                              ResumeFileFormat format, ResumeFileRole fileRole,
                              StoragePurpose storagePurpose, UUID storageObjectId,
                              String originalFilename) {
        this.userId = userId;
        this.resumeDocumentId = resumeDocumentId;
        this.kind = kind;
        this.format = format;
        this.fileRole = fileRole;
        this.storagePurpose = storagePurpose;
        this.storageObjectId = storageObjectId;
        this.originalFilename = originalFilename;
    }
}

