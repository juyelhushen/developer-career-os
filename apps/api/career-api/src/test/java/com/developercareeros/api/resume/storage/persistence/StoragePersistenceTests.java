package com.developercareeros.api.resume.storage.persistence;

import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.resume.storage.DocumentFormat;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles({"test", "dev"})
@Import(IdentityTestConfiguration.class)
@Transactional
class StoragePersistenceTests {
    @Autowired StorageOperationRepository operations;
    @Autowired StorageOperationAttemptRepository attempts;
    @Autowired EntityManager entityManager;
    @Autowired JdbcTemplate jdbc;

    @Test
    void persistsAssignedIdsAuditingEnumsAndOwnerScopedAttempts() {
        UUID user = UUID.randomUUID();
        UUID operationId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        StorageOperation operation = operations.saveAndFlush(new StorageOperation(operationId, user,
                StorageOperationType.UPLOAD, "a".repeat(64), DocumentFormat.PDF, null,
                null, null, null, Instant.parse("2030-01-01T00:00:00Z")));
        StorageOperationAttempt attempt = attempts.saveAndFlush(new StorageOperationAttempt(
                attemptId, operation, 0, "private-bucket", "quarantine/private-key"));
        assertThat(operation.getCreatedAt()).isNotNull();
        assertThat(operation.getUpdatedAt()).isNotNull();
        assertThat(attempt.getCreatedAt()).isNotNull();
        entityManager.clear();

        assertThat(operations.findByOperationIdAndOwnerId(operationId, UUID.randomUUID())).isEmpty();
        var loaded = operations.findByOperationIdAndOwnerId(operationId, user).orElseThrow();
        assertThat(loaded.getStatus()).isEqualTo(StorageOperationStatus.RESERVED);
        assertThat(loaded.getOperationType()).isEqualTo(StorageOperationType.UPLOAD);
        assertThat(loaded.getFormat()).isEqualTo(DocumentFormat.PDF);
        assertThat(attempts.findByAttemptIdAndOperationOperationIdAndOperationOwnerId(attemptId, operationId, user))
                .get().satisfies(value -> {
                    assertThat(value.getState()).isEqualTo(StorageAttemptState.PREPARED);
                    assertThat(value.getOperation().getOperationId()).isEqualTo(operationId);
                    assertThat(value.toString()).doesNotContain("private-bucket", "private-key");
                });
        assertThat(attempts.findByAttemptIdAndOperationOperationIdAndOperationOwnerId(attemptId, operationId, UUID.randomUUID())).isEmpty();
        assertThat(loaded.toString()).doesNotContain("private-bucket", "private-key");
        assertThat(jdbc.queryForObject("select operation_type from storage_operations where operation_id = ?",
                String.class, operationId)).isEqualTo("UPLOAD");
    }

    @Test
    void duplicateAssignedOperationIdInsertsInsteadOfMerging() {
        UUID operationId = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        operations.saveAndFlush(new StorageOperation(operationId, owner, StorageOperationType.UPLOAD,
                "a".repeat(64), DocumentFormat.PDF, null, null, null, null, Instant.now().plusSeconds(60)));
        entityManager.clear();
        assertThatThrownBy(() -> operations.saveAndFlush(new StorageOperation(operationId, owner,
                StorageOperationType.UPLOAD, "a".repeat(64), DocumentFormat.PDF, null,
                null, null, null, Instant.now().plusSeconds(60)))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateDestinationIsRejected() {
        UUID owner = UUID.randomUUID();
        var first = operations.saveAndFlush(new StorageOperation(UUID.randomUUID(), owner, StorageOperationType.UPLOAD,
                "a".repeat(64), DocumentFormat.PDF, null, null, null, null, Instant.now().plusSeconds(60)));
        var second = operations.saveAndFlush(new StorageOperation(UUID.randomUUID(), owner, StorageOperationType.UPLOAD,
                "b".repeat(64), DocumentFormat.DOCX, null, null, null, null, Instant.now().plusSeconds(60)));
        attempts.saveAndFlush(new StorageOperationAttempt(UUID.randomUUID(), first, 0, "bucket", "same-key"));
        assertThatThrownBy(() -> attempts.saveAndFlush(new StorageOperationAttempt(UUID.randomUUID(), second, 0,
                "bucket", "same-key"))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void loadsPromotionAndCompletedAttemptMetadata() {
        UUID owner = UUID.randomUUID();
        UUID operationId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        var operation = operations.saveAndFlush(new StorageOperation(operationId, owner, StorageOperationType.PROMOTION,
                "b".repeat(64), DocumentFormat.DOCX, "a".repeat(64), "bucket", "quarantine/source", "source-version",
                Instant.now().plusSeconds(60)));
        attempts.saveAndFlush(new StorageOperationAttempt(attemptId, operation, 1, "bucket", "verified/destination"));
        jdbc.update("update storage_operation_attempts set state='SELECTED', observed_version_id=?, observed_size_bytes=?, observed_checksum=? where attempt_id=?",
                "destination-version", 20L, "a".repeat(64), attemptId);
        jdbc.update("update storage_operations set status='COMPLETED', selected_attempt_id=?, size_bytes=?, actual_checksum=? where operation_id=?",
                attemptId, 20L, "a".repeat(64), operationId);
        entityManager.clear();
        var loaded = operations.findByOperationIdAndOwnerId(operationId, owner).orElseThrow();
        var selected = attempts.findByAttemptIdAndOperationOperationIdAndOperationOwnerId(attemptId, operationId, owner).orElseThrow();
        assertThat(loaded.getStatus()).isEqualTo(StorageOperationStatus.COMPLETED);
        assertThat(loaded.getSelectedAttemptId()).isEqualTo(attemptId);
        assertThat(loaded.getSourceVersionId()).isEqualTo("source-version");
        assertThat(selected.getState()).isEqualTo(StorageAttemptState.SELECTED);
        assertThat(selected.getObservedVersionId()).isEqualTo("destination-version");
        assertThat(selected.getObservedSizeBytes()).isEqualTo(20);
    }
}
