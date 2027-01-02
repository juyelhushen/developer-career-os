package com.developercareeros.api.resume.service;

import com.developercareeros.api.identity.repository.IdentityUserRepository;
import com.developercareeros.api.resume.repository.CurrentResumeSlotRepository;
import com.developercareeros.api.resume.repository.DocumentStorageObjectRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentArtifactSetRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentFileRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentRepository;
import com.developercareeros.api.resume.storage.DocumentStorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class ResumeTransactionCleanupTests {
    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void rolledBackTransactionDeletesKnownStagedObject() {
        DocumentStorageService storage =
                mock(DocumentStorageService.class);
        ResumeManagementService storageService = new ResumeManagementService(
                mock(IdentityUserRepository.class),
                mock(ResumeDocumentRepository.class),
                mock(ResumeDocumentFileRepository.class),
                mock(ResumeDocumentArtifactSetRepository.class),
                mock(CurrentResumeSlotRepository.class),
                mock(DocumentStorageObjectRepository.class),
                storage,
                mock(ResumeUploadValidator.class)
        );
        TransactionSynchronizationManager.initSynchronization();
        storageService.cleanupOnRollback("known-key");
        for (TransactionSynchronization synchronization :
                TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }
        verify(storage).delete("known-key");
    }

    @Test
    void unknownTransactionOutcomeNeverDeletesAFile() {
        DocumentStorageService storage = mock(DocumentStorageService.class);
        ResumeManagementService storageService = new ResumeManagementService(
                mock(IdentityUserRepository.class),
                mock(ResumeDocumentRepository.class),
                mock(ResumeDocumentFileRepository.class),
                mock(ResumeDocumentArtifactSetRepository.class),
                mock(CurrentResumeSlotRepository.class),
                mock(DocumentStorageObjectRepository.class),
                storage,
                mock(ResumeUploadValidator.class)
        );
        TransactionSynchronizationManager.initSynchronization();
        storageService.cleanupOnRollback("unknown-key");
        for (TransactionSynchronization synchronization :
                TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCompletion(TransactionSynchronization.STATUS_UNKNOWN);
        }
        verify(storage, never()).delete("unknown-key");
    }

    @Test
    void committedAndUnknownOutcomesAreNotRollbackCleanup() {
        DocumentStorageService storage = mock(DocumentStorageService.class);
        ResumeManagementService storageService = new ResumeManagementService(
                mock(IdentityUserRepository.class),
                mock(ResumeDocumentRepository.class),
                mock(ResumeDocumentFileRepository.class),
                mock(ResumeDocumentArtifactSetRepository.class),
                mock(CurrentResumeSlotRepository.class),
                mock(DocumentStorageObjectRepository.class),
                storage,
                mock(ResumeUploadValidator.class)
        );
        TransactionSynchronizationManager.initSynchronization();
        storageService.cleanupOnRollback("committed-key");
        for (TransactionSynchronization synchronization :
                TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        }
        verify(storage, never()).delete("committed-key");
    }
}
