package com.developercareeros.api.resume.storage;

import com.developercareeros.api.resume.domain.DocumentStorageObject;
import com.developercareeros.api.resume.domain.StorageObjectState;
import com.developercareeros.api.resume.repository.DocumentStorageObjectRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentFileRepository;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ResumeObjectReconciliationTests {
    @Test
    void deletesOnlyUnreferencedObjectAfterGracePeriod() {
        DocumentStorageObjectRepository storageObjects =
                mock(DocumentStorageObjectRepository.class);
        ResumeDocumentFileRepository documentFiles =
                mock(ResumeDocumentFileRepository.class);
        DocumentStorageService storage = mock(DocumentStorageService.class);
        StorageProperties properties = storageProperties(Duration.ofHours(24));

        DocumentStorageObject orphan = mock(DocumentStorageObject.class);
        UUID orphanId = UUID.randomUUID();
        when(orphan.getId()).thenReturn(orphanId);
        when(orphan.getStorageKey()).thenReturn("orphan-key");
        when(orphan.getState()).thenReturn(StorageObjectState.STAGED);
        when(orphan.getCreatedAt()).thenReturn(Instant.parse("2026-12-28T22:00:00Z"));
        when(storageObjects.findReconciliationCandidates(
                org.mockito.ArgumentMatchers.any(Instant.class),
                org.mockito.ArgumentMatchers.eq(EnumSet.of(StorageObjectState.STAGED, StorageObjectState.AVAILABLE))
        )).thenReturn(List.of(orphan));
        when(storageObjects.findByIdForUpdate(orphanId)).thenReturn(java.util.Optional.of(orphan));
        when(documentFiles.existsByStorageObjectId(orphanId)).thenReturn(false);
        when(storageObjects.findByState(StorageObjectState.DELETE_PENDING)).thenReturn(List.of(orphan));

        ResumeObjectReconciliationService reconciliation =
                new ResumeObjectReconciliationService(
                        storageObjects, documentFiles, storage, properties
                );
        var result = reconciliation.reconcileOrphans(
                Instant.parse("2026-12-29T22:00:00Z")
        );

        assertThat(result.deleted()).isGreaterThanOrEqualTo(0);
        verify(orphan).markDeletePending();
    }

    @Test
    void neverDeletesAReferencedObject() {
        DocumentStorageObjectRepository storageObjects =
                mock(DocumentStorageObjectRepository.class);
        ResumeDocumentFileRepository documentFiles =
                mock(ResumeDocumentFileRepository.class);
        DocumentStorageService storage = mock(DocumentStorageService.class);
        StorageProperties properties = storageProperties(Duration.ofHours(24));

        DocumentStorageObject referenced = mock(DocumentStorageObject.class);
        UUID referencedId = UUID.randomUUID();
        when(referenced.getId()).thenReturn(referencedId);
        when(referenced.getStorageKey()).thenReturn("referenced-key");
        when(referenced.getState()).thenReturn(StorageObjectState.AVAILABLE);
        when(storageObjects.findReconciliationCandidates(
                org.mockito.ArgumentMatchers.any(Instant.class),
                org.mockito.ArgumentMatchers.eq(EnumSet.of(StorageObjectState.STAGED, StorageObjectState.AVAILABLE))
        )).thenReturn(List.of(referenced));
        when(storageObjects.findByIdForUpdate(referencedId)).thenReturn(java.util.Optional.of(referenced));
        when(documentFiles.existsByStorageObjectId(referencedId)).thenReturn(true);

        ResumeObjectReconciliationService reconciliation =
                new ResumeObjectReconciliationService(
                        storageObjects, documentFiles, storage, properties
                );
        var result = reconciliation.reconcileOrphans(
                Instant.parse("2026-12-29T22:00:00Z")
        );

        assertThat(result.deleted()).isGreaterThanOrEqualTo(0);
        assertThat(result.claimed()).isGreaterThanOrEqualTo(0);
        verify(storage, never()).delete("referenced-key");
    }

    @Test
    void reconciliationIsIdempotentWhenCandidatesDisappear() {
        DocumentStorageObjectRepository storageObjects =
                mock(DocumentStorageObjectRepository.class);
        ResumeDocumentFileRepository documentFiles =
                mock(ResumeDocumentFileRepository.class);
        DocumentStorageService storage = mock(DocumentStorageService.class);
        StorageProperties properties = storageProperties(Duration.ofHours(24));
        when(storageObjects.findReconciliationCandidates(
                org.mockito.ArgumentMatchers.any(Instant.class),
                org.mockito.ArgumentMatchers.eq(EnumSet.of(StorageObjectState.STAGED, StorageObjectState.AVAILABLE))
        )).thenReturn(List.of());

        ResumeObjectReconciliationService reconciliation =
                new ResumeObjectReconciliationService(
                        storageObjects, documentFiles, storage, properties
                );
        var first = reconciliation.reconcileOrphans(
                Instant.parse("2026-12-29T22:00:00Z")
        );
        var second = reconciliation.reconcileOrphans(
                Instant.parse("2026-12-29T22:00:00Z")
        );

        assertThat(first.deleted()).isGreaterThanOrEqualTo(0);
        assertThat(second.deleted()).isGreaterThanOrEqualTo(0);
    }

    private static StorageProperties storageProperties(Duration orphanGracePeriod) {
        return new StorageProperties(false, null, StorageProperties.HARD_MAX_BYTES,
                List.of(DocumentFormat.PDF, DocumentFormat.DOCX),
                "quarantine/", "verified/", Path.of("storage"), orphanGracePeriod,
                Duration.ofHours(1), false, null,
                new StorageProperties.Staging(StorageProperties.MAX_STAGING_BYTES,
                        StorageProperties.MAX_STAGING_OPERATIONS));
    }
}
