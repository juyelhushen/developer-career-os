package com.developercareeros.api.resume.storage.persistence;

import org.springframework.data.repository.Repository;
import java.util.Optional;
import java.util.UUID;

public interface StorageOperationAttemptRepository extends Repository<StorageOperationAttempt, UUID> {
    StorageOperationAttempt saveAndFlush(StorageOperationAttempt attempt);
    Optional<StorageOperationAttempt> findByAttemptIdAndOperationOperationIdAndOperationOwnerId(
            UUID attemptId, UUID operationId, UUID ownerId);
}
