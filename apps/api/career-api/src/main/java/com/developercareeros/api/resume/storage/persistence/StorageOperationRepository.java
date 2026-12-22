package com.developercareeros.api.resume.storage.persistence;

import org.springframework.data.repository.Repository;
import java.util.Optional;
import java.util.UUID;

public interface StorageOperationRepository extends Repository<StorageOperation, UUID> {
    StorageOperation saveAndFlush(StorageOperation operation);
    Optional<StorageOperation> findByOperationIdAndOwnerId(UUID operationId, UUID ownerId);
}
