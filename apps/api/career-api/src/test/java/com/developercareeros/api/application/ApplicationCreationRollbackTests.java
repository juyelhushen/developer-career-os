package com.developercareeros.api.application;

import com.developercareeros.api.application.dto.ApplicationRequest;
import com.developercareeros.api.application.dto.ApplicationStatusRequest;
import com.developercareeros.api.application.domain.entity.JobApplication;
import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.application.repository.ApplicationStatusHistoryRepository;
import com.developercareeros.api.application.repository.JobApplicationRepository;
import com.developercareeros.api.application.service.ApplicationService;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles({"test", "dev"})
@Import(IdentityTestConfiguration.class)
class ApplicationCreationRollbackTests {
    @Autowired ApplicationService service;
    @Autowired JobApplicationRepository applications;
    @MockitoBean ApplicationStatusHistoryRepository history;
    @Autowired JdbcTemplate jdbc;

    @Test
    void failureWritingHistoryRollsBackApplication() {
        UUID user = UUID.randomUUID();
        when(history.save(any())).thenThrow(new IllegalStateException("test failure"));
        var request = new ApplicationRequest("Acme", "Engineer", null, null, null, null, null,
                null, null, null, null, null, null, null, null);
        assertThatThrownBy(() -> service.create(user, request)).isInstanceOf(IllegalStateException.class);
        assertThat(applications.findByUserIdAndArchivedAtIsNullOrderByUpdatedAtDescIdDesc(user,
                org.springframework.data.domain.PageRequest.of(0, 10))).isEmpty();
    }

    @Test
    void failureWritingHistoryRollsBackStatusAndVersion() {
        UUID user = UUID.randomUUID();
        JobApplication application = applications.saveAndFlush(new JobApplication(user, "Acme", "Engineer"));
        jdbc.update("insert into application_status_history (id, application_id, new_status, changed_at) values (?, ?, 'SAVED', current_timestamp)",
                UUID.randomUUID(), application.getId());
        when(history.save(any())).thenThrow(new IllegalStateException("test failure"));
        assertThatThrownBy(() -> service.changeStatus(user, application.getId(),
                new ApplicationStatusRequest(ApplicationStatus.APPLIED.name(), application.getVersion(), "note")))
                .isInstanceOf(IllegalStateException.class);
        JobApplication reloaded = applications.findById(application.getId()).orElseThrow();
        assertThat(reloaded.getApplicationStatus()).isEqualTo(ApplicationStatus.SAVED);
        assertThat(reloaded.getVersion()).isEqualTo(application.getVersion());
        assertThat(jdbc.queryForObject("select count(*) from application_status_history where application_id = ?",
                Integer.class, application.getId())).isEqualTo(1);
    }
}
