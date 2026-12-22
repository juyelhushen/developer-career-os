package com.developercareeros.api.application;

import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.identity.PostgresIntegrationDatabaseGuard;
import com.developercareeros.api.application.dto.ApplicationRequest;
import com.developercareeros.api.application.dto.ApplicationStatusRequest;
import com.developercareeros.api.application.dto.InterviewRequest;
import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.application.service.ApplicationListParameters;
import com.developercareeros.api.application.service.ApplicationService;
import com.developercareeros.api.application.service.InterviewService;
import com.developercareeros.api.application.repository.ApplicationStatusHistoryRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.UUID;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_IT", matches = "true")
@ActiveProfiles("postgres-it")
@SpringBootTest
@ContextConfiguration(initializers = PostgresIntegrationDatabaseGuard.class)
@Import(IdentityTestConfiguration.class)
@Transactional
class PostgresJobApplicationIntegrationTests {
    @Autowired Flyway flyway;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApplicationService service;
    @Autowired ApplicationStatusHistoryRepository history;
    @Autowired InterviewService interviewService;

    @Test
    void interviewCrudAndUpcomingQueryUsePostgres() {
        UUID user = UUID.randomUUID();
        String email = user + "@example.test";
        jdbc.update("insert into identity_users (id, email, normalized_email, status) values (?, ?, ?, 'PENDING_VERIFICATION')",
                user, email, email);
        var app = service.create(user, new ApplicationRequest("Acme", "Engineer", null, null, null, null,
                null, null, null, null, null, null, null, null, null));
        var request = new InterviewRequest("Coding", "CODING", Instant.now().plus(10, ChronoUnit.DAYS),
                "SCHEDULED", null, null, null, null, null);
        var created = interviewService.create(user, app.id(), request);
        assertThat(interviewService.list(user, app.id())).hasSize(1);
        assertThat(interviewService.upcoming(user, new LinkedMultiValueMap<>()).items())
                .singleElement().satisfies(item -> assertThat(item.interview().id()).isEqualTo(created.id()));
        interviewService.delete(user, app.id(), created.id());
        assertThat(interviewService.list(user, app.id())).isEmpty();
        assertThat(service.statusHistory(user, app.id())).hasSize(1);
    }

    @Test
    void transitionPersistsHistoryInPostgres() {
        UUID user = UUID.randomUUID();
        String email = user + "@example.test";
        jdbc.update("insert into identity_users (id, email, normalized_email, status) values (?, ?, ?, 'PENDING_VERIFICATION')",
                user, email, email);
        var created = service.create(user, new ApplicationRequest("Acme", "Engineer", null, null, null,
                null, null, null, null, null, null, null, null, null, null));
        var updated = service.changeStatus(user, created.id(),
                new ApplicationStatusRequest(ApplicationStatus.APPLIED.name(), created.version(), "Applied"));
        assertThat(updated.applicationStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(updated.version()).isEqualTo(created.version() + 1);
        assertThat(service.statusHistory(user, created.id())).hasSize(2);
        assertThat(service.statusHistory(user, created.id()).getLast().previousStatus()).isEqualTo(ApplicationStatus.SAVED);
    }

    @Test
    void servicePersistsInitialHistoryAndFiltersWithPostgres() {
        UUID user = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        for (UUID id : new UUID[]{user, other}) {
            String email = id + "@example.test";
            jdbc.update("insert into identity_users (id, email, normalized_email, status) values (?, ?, ?, 'PENDING_VERIFICATION')",
                    id, email, email);
        }
        var request = new ApplicationRequest("Acme 100%", "Java Engineer", null, "https://example.com", null,
                null, null, null, null, null, null, null, null, null, null);
        var created = service.create(user, request);
        service.create(other, request);
        assertThat(history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(created.id(), user))
                .singleElement().satisfies(entry -> assertThat(entry.getPreviousStatus()).isNull());
        var params = new LinkedMultiValueMap<String, String>();
        params.add("company", "100%");
        params.add("title", "java");
        params.add("status", "SAVED");
        assertThat(service.list(user, ApplicationListParameters.parse(params)).items())
                .singleElement().satisfies(item -> assertThat(item.id()).isEqualTo(created.id()));
    }

    @Test
    void validatesMigrationsAndEnforcesDomainConstraints() {
        flyway.validate();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("8");
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            UUID user = UUID.randomUUID();
            UUID application = UUID.randomUUID();
            try (var statement = connection.prepareStatement(
                    "insert into identity_users (id, email, normalized_email, status) values (?, ?, ?, 'PENDING_VERIFICATION')")) {
                String email = user + "@example.test";
                statement.setObject(1, user);
                statement.setString(2, email);
                statement.setString(3, email);
                statement.executeUpdate();
            }
            try (var statement = connection.prepareStatement(
                    "insert into job_applications (id, user_id, company_name, job_title) values (?, ?, 'Company', 'Engineer')")) {
                statement.setObject(1, application);
                statement.setObject(2, user);
                statement.executeUpdate();
            }
            assertThat(jdbc.queryForObject("select application_status from job_applications where id = ?", String.class, application))
                    .isEqualTo("SAVED");
            rejects(connection, "update job_applications set minimum_salary = -1 where id = '" + application + "'");
            rejects(connection, "update job_applications set minimum_salary = 10, maximum_salary = 9 where id = '" + application + "'");
            rejects(connection, "update job_applications set currency = 'inr' where id = '" + application + "'");
            rejects(connection, "update job_applications set job_url = 'ftp://example.com' where id = '" + application + "'");
            rejects(connection, "update job_applications set company_name = null where id = '" + application + "'");
            rejects(connection, "update job_applications set application_status = 'INVALID' where id = '" + application + "'");
            rejects(connection, "insert into job_applications (user_id, company_name, job_title) values ('" + UUID.randomUUID() + "', 'Company', 'Engineer')");
            rejects(connection, "insert into job_applications (id, user_id, company_name, job_title) values ('" + application + "', '" + user + "', 'Company', 'Engineer')");
            rejects(connection, "insert into application_status_history (application_id, new_status) values ('" + UUID.randomUUID() + "', 'SAVED')");
            rejects(connection, "insert into interview_rounds (application_id, round_name, interview_type, status) values ('" + application + "', 'HR', 'HR', 'SCHEDULED')");
            rejects(connection, "insert into application_status_history (application_id, previous_status, new_status) values ('" + application + "', 'SAVED', 'SAVED')");
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("insert into application_status_history (application_id, new_status) values ('" + application + "', 'SAVED')");
                statement.executeUpdate("insert into interview_rounds (application_id, round_name, interview_type, status, scheduled_at) values ('"
                        + application + "', 'HR', 'HR', 'SCHEDULED', current_timestamp)");
            }
            rejects(connection, "insert into application_status_history (application_id, new_status) values ('" + application + "', 'SAVED')");
            rejects(connection, "delete from job_applications where id = '" + application + "'");
            rejects(connection, "delete from identity_users where id = '" + user + "'");
            return null;
        });
    }

    private static void rejects(Connection connection, String sql) throws SQLException {
        Savepoint savepoint = connection.setSavepoint();
        try {
            assertThatThrownBy(() -> {
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate(sql);
                }
            }).isInstanceOf(SQLException.class);
        } finally {
            connection.rollback(savepoint);
        }
    }
}
