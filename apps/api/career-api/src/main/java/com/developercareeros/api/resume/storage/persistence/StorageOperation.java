package com.developercareeros.api.resume.storage.persistence;

import com.developercareeros.api.careerprofile.entity.AuditableEntity;
import com.developercareeros.api.resume.storage.DocumentFormat;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "storage_operations")
public class StorageOperation extends AuditableEntity implements Persistable<UUID> {
    @Id
    @Column(name = "operation_id", nullable = false, updatable = false)
    private UUID operationId;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation_type", nullable = false, updatable = false, length = 16)
    private StorageOperationType operationType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private StorageOperationStatus status;

    @Column(name = "request_fingerprint", nullable = false, updatable = false, length = 64)
    private String requestFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 8)
    private DocumentFormat format;

    @Column(name = "expected_checksum", updatable = false, length = 64)
    private String expectedChecksum;
    @Column(name = "actual_checksum", length = 64)
    private String actualChecksum;
    @Column(name = "size_bytes")
    private Long sizeBytes;
    @Column(name = "source_bucket", updatable = false, length = 255)
    private String sourceBucket;
    @Column(name = "source_key", updatable = false, length = 1024)
    private String sourceKey;
    @Column(name = "source_version_id", updatable = false, length = 1024)
    private String sourceVersionId;
    @Column(name = "selected_attempt_id")
    private UUID selectedAttemptId;
    @Column(nullable = false)
    private long generation;
    @Column(name = "lease_token")
    private UUID leaseToken;
    @Column(name = "lease_until")
    private Instant leaseUntil;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    @Column(name = "next_reconcile_at")
    private Instant nextReconcileAt;
    @Column(name = "failure_code", length = 64)
    private String failureCode;

    protected StorageOperation() {}

    public StorageOperation(UUID operationId, UUID ownerId, StorageOperationType operationType,
                            String requestFingerprint, DocumentFormat format, String expectedChecksum,
                            String sourceBucket, String sourceKey, String sourceVersionId, Instant expiresAt) {
        this.operationId = operationId;
        this.ownerId = ownerId;
        this.operationType = operationType;
        this.requestFingerprint = requestFingerprint;
        this.format = format;
        this.expectedChecksum = expectedChecksum;
        this.sourceBucket = sourceBucket;
        this.sourceKey = sourceKey;
        this.sourceVersionId = sourceVersionId;
        this.expiresAt = expiresAt;
        this.status = StorageOperationStatus.RESERVED;
    }

    public UUID getOperationId() { return operationId; }
    @Override public UUID getId() { return operationId; }
    @Override @Transient public boolean isNew() { return getCreatedAt() == null; }
    public UUID getOwnerId() { return ownerId; }
    public StorageOperationType getOperationType() { return operationType; }
    public StorageOperationStatus getStatus() { return status; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public DocumentFormat getFormat() { return format; }
    public String getExpectedChecksum() { return expectedChecksum; }
    public String getActualChecksum() { return actualChecksum; }
    public Long getSizeBytes() { return sizeBytes; }
    public String getSourceBucket() { return sourceBucket; }
    public String getSourceKey() { return sourceKey; }
    public String getSourceVersionId() { return sourceVersionId; }
    public UUID getSelectedAttemptId() { return selectedAttemptId; }
    public long getGeneration() { return generation; }
    public UUID getLeaseToken() { return leaseToken; }
    public Instant getLeaseUntil() { return leaseUntil; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getNextReconcileAt() { return nextReconcileAt; }
    public String getFailureCode() { return failureCode; }
}
