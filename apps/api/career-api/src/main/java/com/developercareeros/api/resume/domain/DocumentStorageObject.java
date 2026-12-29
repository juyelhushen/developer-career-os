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
@Table(name = "document_storage_objects")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentStorageObject extends AuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 20, updatable = false)
    private String provider = "LOCAL";

    @Column(name = "storage_key", nullable = false, length = 64, updatable = false)
    private String storageKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, updatable = false)
    private StoragePurpose purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StorageObjectState state = StorageObjectState.STAGED;

    @Column(nullable = false, length = 64, updatable = false)
    private String sha256;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "content_type", nullable = false, length = 127, updatable = false)
    private String contentType;

    @Version
    @Column(nullable = false)
    private long version;

    public DocumentStorageObject(UUID userId, String storageKey, StoragePurpose purpose,
                                 String sha256, long sizeBytes, String contentType) {
        this.userId = userId;
        this.storageKey = storageKey;
        this.purpose = purpose;
        this.sha256 = sha256;
        this.sizeBytes = sizeBytes;
        this.contentType = contentType;
    }

    public void markDeletePending() {
        if (this.state == StorageObjectState.DELETE_PENDING
                || this.state == StorageObjectState.DELETED) {
            throw new IllegalStateException("Deleted or pending storage objects cannot be retired again.");
        }
        if (this.state != StorageObjectState.STAGED
                && this.state != StorageObjectState.AVAILABLE) {
            throw new IllegalStateException("Only staged or available storage objects can be retired.");
        }
        this.state = StorageObjectState.DELETE_PENDING;
    }

    public void markDeleted() {
        this.state = StorageObjectState.DELETED;
    }

    public void markAvailable() {
        if (this.state != StorageObjectState.STAGED) {
            throw new IllegalStateException("Only staged storage objects can become available.");
        }
        this.state = StorageObjectState.AVAILABLE;
    }

    public boolean canAssociate() {
        return this.state == StorageObjectState.STAGED;
    }
}
