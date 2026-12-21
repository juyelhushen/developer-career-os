package com.developercareeros.api.application;

import com.developercareeros.api.TestCurrentUserConfiguration;
import com.developercareeros.api.application.domain.entity.ApplicationStatusHistory;
import com.developercareeros.api.application.domain.entity.InterviewRound;
import com.developercareeros.api.application.domain.entity.JobApplication;
import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.application.domain.enums.InterviewStatus;
import com.developercareeros.api.application.domain.enums.InterviewType;
import com.developercareeros.api.application.repository.ApplicationStatusHistoryRepository;
import com.developercareeros.api.application.repository.InterviewRoundRepository;
import com.developercareeros.api.application.repository.JobApplicationRepository;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles({"test", "dev"})
@Import({TestCurrentUserConfiguration.class, IdentityTestConfiguration.class})
@Transactional
class JobApplicationRepositoryTests {
    @Autowired JobApplicationRepository applications;
    @Autowired ApplicationStatusHistoryRepository history;
    @Autowired InterviewRoundRepository interviews;
    @Autowired EntityManager entityManager;
    @Autowired JdbcTemplate jdbc;

    @Test
    void persistsEntitiesAndScopesAndOrdersChildren() {
        UUID user = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        JobApplication application = applications.saveAndFlush(new JobApplication(user, "Company", "Engineer"));
        assertThat(application.getId()).isNotNull();
        assertThat(application.getApplicationStatus()).isEqualTo(ApplicationStatus.SAVED);
        assertThat(application.getCurrency()).isEqualTo("INR");
        assertThat(application.getCreatedAt()).isNotNull();
        Instant first = Instant.parse("2025-01-01T00:00:00Z");
        history.save(new ApplicationStatusHistory(application, ApplicationStatus.SAVED, ApplicationStatus.APPLIED, first.plusSeconds(1), null));
        ApplicationStatusHistory initial = history.save(
                new ApplicationStatusHistory(application, null, ApplicationStatus.SAVED, first, "initial"));
        assertThat(initial.getId()).isNotNull();
        InterviewRound round = interviews.saveAndFlush(new InterviewRound(application, "Coding", InterviewType.CODING,
                InterviewStatus.SCHEDULED, first));
        entityManager.flush();
        UUID applicationId = application.getId();
        UUID roundId = round.getId();
        entityManager.clear();

        assertThat(applications.findByIdAndUserId(applicationId, user)).isPresent();
        assertThat(applications.findByIdAndUserId(applicationId, other)).isEmpty();
        assertThat(applications.findByUserIdAndArchivedAtIsNullOrderByUpdatedAtDescIdDesc(user, PageRequest.of(0, 10))).hasSize(1);
        assertThat(history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(applicationId, user))
                .extracting(ApplicationStatusHistory::getNewStatus)
                .containsExactly(ApplicationStatus.SAVED, ApplicationStatus.APPLIED);
        assertThat(history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(applicationId, other)).isEmpty();
        assertThat(interviews.findByIdAndApplicationIdAndApplicationUserId(roundId, applicationId, user)).isPresent();
        assertThat(interviews.findByIdAndApplicationIdAndApplicationUserId(roundId, applicationId, other)).isEmpty();
        assertThat(interviews.findByApplicationIdAndApplicationUserIdOrderByScheduledAtAscIdAsc(applicationId, user)).hasSize(1);
        assertThat(roundId).isNotNull();
    }

    @Test
    void mutableEntitiesIncrementVersionsAndPersistEnums() {
        JobApplication application = applications.saveAndFlush(new JobApplication(UUID.randomUUID(), "Before", "Engineer"));
        InterviewRound round = interviews.saveAndFlush(new InterviewRound(application, "HR", InterviewType.HR,
                InterviewStatus.SCHEDULED, Instant.parse("2025-01-01T00:00:00Z")));
        long applicationVersion = application.getVersion();
        long roundVersion = round.getVersion();
        application.setApplicationStatus(ApplicationStatus.OFFER);
        round.setStatus(InterviewStatus.COMPLETED);
        applications.flush();
        interviews.flush();
        assertThat(application.getVersion()).isEqualTo(applicationVersion + 1);
        assertThat(round.getVersion()).isEqualTo(roundVersion + 1);
        UUID id = application.getId();
        UUID roundId = round.getId();
        entityManager.clear();
        assertThat(applications.findById(id).orElseThrow().getApplicationStatus()).isEqualTo(ApplicationStatus.OFFER);
        assertThat(interviews.findById(roundId).orElseThrow().getStatus()).isEqualTo(InterviewStatus.COMPLETED);
    }

    @Test
    void everyApplicationStatusRoundTrips() {
        JobApplication application = applications.saveAndFlush(new JobApplication(UUID.randomUUID(), "Company", "Engineer"));
        UUID id = application.getId();
        for (ApplicationStatus status : ApplicationStatus.values()) {
            application.setApplicationStatus(status);
            applications.flush();
            entityManager.clear();
            application = applications.findById(id).orElseThrow();
            assertThat(application.getApplicationStatus()).isEqualTo(status);
        }
    }

    @Test
    void staleApplicationUpdateIsRejected() {
        JobApplication application = applications.saveAndFlush(new JobApplication(UUID.randomUUID(), "Company", "Engineer"));
        jdbc.update("update job_applications set version = version + 1 where id = ?", application.getId());
        application.setJobTitle("Changed");
        assertThatThrownBy(entityManager::flush).isInstanceOf(OptimisticLockException.class);
    }

    @Test
    void staleInterviewUpdateIsRejected() {
        JobApplication application = applications.saveAndFlush(new JobApplication(UUID.randomUUID(), "Company", "Engineer"));
        InterviewRound round = interviews.saveAndFlush(new InterviewRound(application, "HR", InterviewType.HR,
                InterviewStatus.SCHEDULED, Instant.parse("2025-01-01T00:00:00Z")));
        jdbc.update("update interview_rounds set version = version + 1 where id = ?", round.getId());
        round.setRoundName("Changed");
        assertThatThrownBy(entityManager::flush).isInstanceOf(OptimisticLockException.class);
    }
}
