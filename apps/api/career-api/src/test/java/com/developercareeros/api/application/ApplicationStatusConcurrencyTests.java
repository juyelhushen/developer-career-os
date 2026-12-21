package com.developercareeros.api.application;

import com.developercareeros.api.application.dto.ApplicationRequest;
import com.developercareeros.api.application.dto.ApplicationStatusRequest;
import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.application.repository.ApplicationStatusHistoryRepository;
import com.developercareeros.api.application.repository.JobApplicationRepository;
import com.developercareeros.api.application.service.ApplicationService;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import jakarta.persistence.OptimisticLockException;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles({"test", "dev"})
@Import(IdentityTestConfiguration.class)
class ApplicationStatusConcurrencyTests {
    @Autowired ApplicationService service;
    @Autowired ApplicationStatusHistoryRepository history;
    @Autowired JobApplicationRepository applications;
    @Autowired TransactionTemplate transactions;

    @Test
    void simultaneousTransitionsWithSameVersionHaveOneWinnerAndOneHistoryEntry() throws Exception {
        UUID user = UUID.randomUUID();
        var application = service.create(user, new ApplicationRequest("Acme", "Engineer", null, null, null,
                null, null, null, null, null, null, null, null, null, null));
        CountDownLatch loaded = new CountDownLatch(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> transition(user, application.id(), ApplicationStatus.APPLIED, loaded));
            var second = executor.submit(() -> transition(user, application.id(), ApplicationStatus.OFFER, loaded));
            var responses = java.util.List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            assertThat(responses).containsExactlyInAnyOrder(200, 409);
        }
        var entries = history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(application.id(), user);
        assertThat(entries).hasSize(2);
        assertThat(entries.get(1).getPreviousStatus()).isEqualTo(entries.get(0).getNewStatus());
        assertThat(entries.get(1).getNewStatus()).isIn(
                com.developercareeros.api.application.domain.enums.ApplicationStatus.APPLIED,
                com.developercareeros.api.application.domain.enums.ApplicationStatus.OFFER);
        assertThat(applications.findById(application.id()).orElseThrow().getApplicationStatus())
                .isEqualTo(entries.get(1).getNewStatus());
    }

    private int transition(UUID user, UUID id, ApplicationStatus status, CountDownLatch loaded) {
        try {
            transactions.executeWithoutResult(transaction -> {
                applications.findByIdAndUserId(id, user).orElseThrow();
                loaded.countDown();
                try {
                    if (!loaded.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent reads timed out");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                service.changeStatus(user, id, new ApplicationStatusRequest(status.name(), 0L, null));
            });
            return 200;
        } catch (OptimisticLockingFailureException | OptimisticLockException ex) {
            return 409;
        }
    }
}
