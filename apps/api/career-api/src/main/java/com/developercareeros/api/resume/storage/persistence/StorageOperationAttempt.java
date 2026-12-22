package com.developercareeros.api.resume.storage.persistence;

import com.developercareeros.api.careerprofile.entity.AuditableEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "storage_operation_attempts", uniqueConstraints = {
        @UniqueConstraint(name = "uq_storage_attempt_parent", columnNames = {"operation_id", "attempt_id"}),
        @UniqueConstraint(name = "uq_storage_attempt_destination", columnNames = {"destination_bucket", "destination_key"})
})
public class StorageOperationAttempt extends AuditableEntity implements Persistable<UUID> {
    @Id
    @Column(name = "attempt_id", nullable = false, updatable = false)
    private UUID attemptId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operation_id", nullable = false, updatable = false)
    private StorageOperation operation;
    @Column(nullable = false, updatable = false)
    private long generation;
    @Column(name = "destination_bucket", nullable = false, updatable = false, length = 255)
    private String destinationBucket;
    @Column(name = "destination_key", nullable = false, updatable = false, length = 1024)
    private String destinationKey;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private StorageAttemptState state;
    @Column(name = "observed_version_id", length = 1024)
    private String observedVersionId;
    @Column(name = "observed_size_bytes")
    private Long observedSizeBytes;
    @Column(name = "observed_checksum", length = 64)
    private String observedChecksum;
    @Column(name = "sent_at")
    private Instant sentAt;
    @Column(name = "next_cleanup_at")
    private Instant nextCleanupAt;
    @Column(name = "failure_code", length = 64)
    private String failureCode;

    protected StorageOperationAttempt() {}

    public StorageOperationAttempt(UUID attemptId, StorageOperation operation, long generation,
                                   String destinationBucket, String destinationKey) {
        this.attemptId = attemptId;
        this.operation = operation;
        this.generation = generation;
        this.destinationBucket = destinationBucket;
        this.destinationKey = destinationKey;
        this.state = StorageAttemptState.PREPARED;
    }

    public UUID getAttemptId() { return attemptId; }
    @Override public UUID getId() { return attemptId; }
    @Override @Transient public boolean isNew() { return getCreatedAt() == null; }
    public StorageOperation getOperation() { return operation; }
    public long getGeneration() { return generation; }
    public String getDestinationBucket() { return destinationBucket; }
    public String getDestinationKey() { return destinationKey; }
    public StorageAttemptState getState() { return state; }
    public String getObservedVersionId() { return observedVersionId; }
    public Long getObservedSizeBytes() { return observedSizeBytes; }
    public String getObservedChecksum() { return observedChecksum; }
    public Instant getSentAt() { return sentAt; }
    public Instant getNextCleanupAt() { return nextCleanupAt; }
    public String getFailureCode() { return failureCode; }
}
