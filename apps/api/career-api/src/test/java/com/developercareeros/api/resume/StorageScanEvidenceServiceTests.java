package com.developercareeros.api.resume;

import com.developercareeros.api.resume.service.StorageScanEvidenceService;
import com.developercareeros.api.resume.storage.DocumentFormat;
import com.developercareeros.api.resume.storage.persistence.StorageAttemptLease;
import com.developercareeros.api.resume.storage.persistence.StorageScanEvidenceCommand;
import com.developercareeros.api.resume.storage.persistence.StorageScanEvidenceOperations;
import com.developercareeros.api.resume.storage.persistence.StorageScanEvidenceResult;
import com.developercareeros.api.resume.storage.persistence.StorageScanEvidenceUnavailableException;
import com.developercareeros.api.resume.storage.persistence.StorageScanOutcome;
import com.developercareeros.api.resume.storage.persistence.StorageScannerProperties;
import com.developercareeros.api.resume.storage.persistence.StorageSourceIdentity;
import com.developercareeros.api.resume.storage.persistence.StorageProvider;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class StorageScanEvidenceServiceTests {
    private static final UUID NAMESPACE = UUID.fromString("11111111-2222-4333-8444-555555555555");

    @Test
    void recordsThroughOnlyTheConfiguredScannerBoundary() {
        var properties = configuredProperties();
        var operations = mock(StorageScanEvidenceOperations.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<StorageScanEvidenceOperations> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(operations);
        var command = command(StorageScanOutcome.CLEAN);
        var result = new StorageScanEvidenceResult(UUID.randomUUID(), 1, UUID.randomUUID(),
                StorageScanOutcome.CLEAN, Instant.now());
        when(operations.record(command)).thenReturn(result);
        var service = new StorageScanEvidenceService(properties, provider);

        assertThat(service.record(command)).isEqualTo(result);
        verify(operations).record(command);
    }

    @Test
    void missingScannerIdentityFailsClosedBeforeDatabaseAccess() {
        var properties = configuredProperties();
        properties.setEnabled(false);
        @SuppressWarnings("unchecked")
        ObjectProvider<StorageScanEvidenceOperations> provider = mock(ObjectProvider.class);
        var service = new StorageScanEvidenceService(properties, provider);

        assertThatThrownBy(() -> service.record(command(StorageScanOutcome.CLEAN)))
                .isInstanceOf(StorageScanEvidenceUnavailableException.class);
        verifyNoInteractions(provider);
    }

    @Test
    void rejectsMalformedImmutableIdentityChecksumAndPolicy() {
        var attempt = lease();
        assertThatThrownBy(() -> new StorageScanEvidenceCommand(attempt, "null", "a".repeat(64),
                DocumentFormat.PDF, "policy", "v1", StorageScanOutcome.CLEAN, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StorageScanEvidenceCommand(attempt, "version-1", "A".repeat(64),
                DocumentFormat.PDF, "policy", "v1", StorageScanOutcome.CLEAN, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StorageScanEvidenceCommand(attempt, "version-1", "a".repeat(64),
                DocumentFormat.PDF, "policy" + (char) 0xD800, "v1",
                StorageScanOutcome.CLEAN, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void leaseAndSourceIdentityExposeTheScannerPersistenceContract() {
        var attempt = lease();
        var source = new StorageSourceIdentity(StorageProvider.S3, NAMESPACE,
                attempt.destinationBucket(), attempt.destinationKey(), "object-version");

        assertThat(attempt.providerCode()).isEqualTo(StorageProvider.S3.protocolCode());
        assertThat(source.provider()).isEqualTo(StorageProvider.S3);
        assertThat(source.providerNamespaceId()).isEqualTo(NAMESPACE);
        assertThat(source.bucket()).isEqualTo(attempt.destinationBucket());
        assertThat(source.key()).isEqualTo(attempt.destinationKey());
        assertThat(source.versionId()).isEqualTo("object-version");
    }

    @Test
    void rejectsMalformedLeaseAndSourceIdentity() {
        assertThatThrownBy(() -> new StorageAttemptLease(null, UUID.randomUUID(), 1, UUID.randomUUID(),
                Instant.now().plusSeconds(30), (short) 1, NAMESPACE, "quarantine", "attempts/object"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StorageAttemptLease(UUID.randomUUID(), UUID.randomUUID(), -1,
                UUID.randomUUID(), Instant.now().plusSeconds(30), (short) 1, NAMESPACE,
                "quarantine", "attempts/object"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StorageSourceIdentity(StorageProvider.S3, NAMESPACE,
                "quarantine", "attempts/object", " NULL "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void redactsObjectIdentityAndLeaseTokenFromDiagnosticStrings() {
        var attempt = lease();
        var command = command(StorageScanOutcome.CLEAN);
        var source = new StorageSourceIdentity(StorageProvider.S3, NAMESPACE,
                attempt.destinationBucket(), attempt.destinationKey(), "object-version-secret");

        assertThat(attempt.toString()).doesNotContain(attempt.leaseToken().toString())
                .doesNotContain(attempt.destinationKey());
        assertThat(source.toString()).doesNotContain(attempt.destinationKey())
                .doesNotContain("object-version-secret");
        assertThat(command.toString()).doesNotContain(attempt.destinationKey())
                .doesNotContain("object-version");
    }

    private static StorageScanEvidenceCommand command(StorageScanOutcome outcome) {
        return new StorageScanEvidenceCommand(lease(), "object-version", "a".repeat(64),
                DocumentFormat.PDF, "approved-policy", "2026-01", outcome, UUID.randomUUID());
    }

    private static StorageAttemptLease lease() {
        return new StorageAttemptLease(UUID.randomUUID(), UUID.randomUUID(), 1, UUID.randomUUID(),
                Instant.now().plusSeconds(30), (short) 1, NAMESPACE, "quarantine", "attempts/object");
    }

    private static StorageScannerProperties configuredProperties() {
        var properties = new StorageScannerProperties();
        properties.setEnabled(true);
        properties.setJdbcUrl("jdbc:postgresql://127.0.0.1:5432/scanner");
        properties.setUsername("scanner-login");
        properties.setPassword("configured-outside-source");
        return properties;
    }
}
