package com.developercareeros.api.application;

import com.developercareeros.api.application.dto.ApplicationRequest;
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
}
