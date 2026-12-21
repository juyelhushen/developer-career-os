package com.developercareeros.api.resume;

import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.resume.domain.ResumeVersionOrigin;
import com.developercareeros.api.resume.domain.ResumeVersionStatus;
import com.developercareeros.api.resume.dto.ResumeRequest;
import com.developercareeros.api.resume.dto.SelectResumeVersionRequest;
import com.developercareeros.api.resume.repository.ResumeVersionRepository;
import com.developercareeros.api.resume.service.ResumeService;
import com.developercareeros.api.resume.service.ResumeVersionAllocator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.dao.OptimisticLockingFailureException;
import jakarta.persistence.OptimisticLockException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles({"test", "dev"})
@Import(IdentityTestConfiguration.class)
class ResumeVersionConcurrencyTests {
    @Autowired ResumeService service;
    @Autowired ResumeVersionAllocator allocator;
    @Autowired ResumeVersionRepository versions;

    @Test
    void parallelAllocationsAreSerializedAndSequential() throws Exception {
        UUID user = UUID.randomUUID();
        UUID resume = service.create(user, new ResumeRequest("Resume", null)).id();
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var one = pool.submit(() -> allocate(start, user, resume));
            var two = pool.submit(() -> allocate(start, user, resume));
            start.countDown();
            assertThat(one.get(30, TimeUnit.SECONDS)).isNotEqualTo(two.get(30, TimeUnit.SECONDS));
        }
        assertThat(versions.findByResumeIdAndResumeUserIdOrderByVersionNumberAsc(resume, user))
                .extracting(version -> version.getVersionNumber()).containsExactly(1, 2);
        assertThat(versions.findByResumeIdAndResumeUserIdAndVersionNumber(resume, user, 2)).isPresent();
    }

    @Test
    void rejectsIncompleteMetadataBeforeAnyAllocation() {
        UUID user = UUID.randomUUID();
        UUID resume = service.create(user, new ResumeRequest("Resume", null)).id();
        assertThatThrownBy(() -> allocator.allocate(user, resume, ResumeVersionOrigin.UPLOAD, "resume.pdf",
                "key", "application/pdf", 0, "a".repeat(64), ResumeVersionStatus.READY))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(versions.findByResumeIdAndResumeUserIdOrderByVersionNumberAsc(resume, user)).isEmpty();
    }

    @Test
    void concurrentActiveSelectionsWithSameExpectedVersionHaveOneWinner() throws Exception {
        UUID user = UUID.randomUUID();
        UUID resume = service.create(user, new ResumeRequest("Resume", null)).id();
        UUID one = allocator.allocate(user, resume, ResumeVersionOrigin.UPLOAD, "a.pdf", "key-a",
                "application/pdf", 100, "a".repeat(64), ResumeVersionStatus.READY);
        UUID two = allocator.allocate(user, resume, ResumeVersionOrigin.UPLOAD, "b.pdf", "key-b",
                "application/pdf", 100, "b".repeat(64), ResumeVersionStatus.READY);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> select(start, user, resume, one));
            var second = pool.submit(() -> select(start, user, resume, two));
            start.countDown();
            assertThat(java.util.List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(service.get(user, resume).resume().activeVersionId()).isIn(one, two);
    }

    private boolean select(CountDownLatch start, UUID user, UUID resume, UUID version) throws Exception {
        if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
        try {
            service.selectVersion(user, resume, new SelectResumeVersionRequest(version, 0L));
            return true;
        } catch (OptimisticLockingFailureException | OptimisticLockException ex) {
            return false;
        }
    }

    private UUID allocate(CountDownLatch start, UUID user, UUID resume) throws Exception {
        if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
        return allocator.allocate(user, resume, ResumeVersionOrigin.UPLOAD, "resume.pdf", UUID.randomUUID().toString(),
                "application/pdf", 100, "a".repeat(64), ResumeVersionStatus.PROCESSING);
    }
}
