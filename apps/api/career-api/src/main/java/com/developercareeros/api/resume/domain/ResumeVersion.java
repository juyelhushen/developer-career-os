package com.developercareeros.api.resume.domain;

import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import java.time.Instant;
import java.util.UUID;

@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "resume_versions", uniqueConstraints = {
        @UniqueConstraint(name = "uq_resume_version_number", columnNames = {"resume_id", "version_number"}),
        @UniqueConstraint(name = "uq_resume_version_parent_id", columnNames = {"resume_id", "id"})
})
public class ResumeVersion {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resume_id", nullable = false, updatable = false)
    private Resume resume;

    @Column(name = "version_number", nullable = false, updatable = false)
    private int versionNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private ResumeVersionOrigin origin;

    @Column(name = "original_filename", updatable = false, length = 255)
    private String originalFilename;

    @Column(name = "storage_key", updatable = false, length = 1024)
    private String storageKey;

    @Column(name = "content_type", updatable = false, length = 100)
    private String contentType;

    @Column(name = "file_size_bytes", updatable = false)
    private Long fileSizeBytes;

    @Column(name = "sha256_checksum", updatable = false, length = 64)
    private String sha256Checksum;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private ResumeVersionStatus status;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ResumeVersion() {}

    public ResumeVersion(Resume resume, int versionNumber, ResumeVersionOrigin origin,
                         String originalFilename, String storageKey, String contentType, Long fileSizeBytes,
                         String sha256Checksum, ResumeVersionStatus status) {
        this.resume = resume;
        this.versionNumber = versionNumber;
        this.origin = origin;
        this.originalFilename = originalFilename;
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.fileSizeBytes = fileSizeBytes;
        this.sha256Checksum = sha256Checksum;
        this.status = status;
    }

    public UUID getId() { return id; }
    public int getVersionNumber() { return versionNumber; }
    public ResumeVersionOrigin getOrigin() { return origin; }
    public String getOriginalFilename() { return originalFilename; }
    public String getContentType() { return contentType; }
    public Long getFileSizeBytes() { return fileSizeBytes; }
    public String getSha256Checksum() { return sha256Checksum; }
    public ResumeVersionStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
