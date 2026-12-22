package com.developercareeros.api.resume;

import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.identity.PostgresIntegrationDatabaseGuard;
import jakarta.persistence.EntityManagerFactory;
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
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_IT", matches = "true")
@ActiveProfiles("postgres-it")
@SpringBootTest
@ContextConfiguration(initializers = PostgresIntegrationDatabaseGuard.class)
@Import(IdentityTestConfiguration.class)
@Transactional
class PostgresResumeIntegrationTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;
    @Autowired EntityManagerFactory entityManagerFactory;

    @Test
    void migrationValidatesAndHibernateStartsAgainstVersionEight() {
        flyway.validate();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("8");
        assertThat(entityManagerFactory.isOpen()).isTrue();
    }

    @Test
    void databaseEnforcesOwnershipVersionMetadataAndSameParentForeignKey() {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            UUID user = UUID.randomUUID();
            UUID first = UUID.randomUUID();
            UUID second = UUID.randomUUID();
            UUID file = UUID.randomUUID();
            String email = user + "@example.test";
            try (var statement = connection.prepareStatement(
                    "insert into identity_users (id, email, normalized_email, status) values (?, ?, ?, 'PENDING_VERIFICATION')")) {
                statement.setObject(1, user);
                statement.setString(2, email);
                statement.setString(3, email);
                statement.executeUpdate();
            }
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("insert into resumes (id, user_id, title) values ('" + first + "', '" + user + "', 'First'), ('" + second + "', '" + user + "', 'Second')");
                statement.executeUpdate("insert into resume_versions (id, resume_id, version_number, origin, status, original_filename, storage_key, content_type, file_size_bytes, sha256_checksum) values ('"
                        + file + "', '" + first + "', 1, 'UPLOAD', 'READY', 'resume.pdf', 'private', 'application/pdf', 100, '" + "a".repeat(64) + "')");
                statement.executeUpdate("update resumes set active_version_id = '" + file + "' where id = '" + first + "'");
            }
            rejects(connection, "insert into resumes (user_id, title) values ('" + UUID.randomUUID() + "', 'Bad owner')");
            rejects(connection, "insert into resumes (user_id, title) values ('" + user + "', ' ')");
            rejects(connection, "update resumes set active_version_id = '" + file + "' where id = '" + second + "'");
            rejects(connection, "insert into resume_versions (resume_id, version_number, origin, status) values ('" + first + "', 1, 'UPLOAD', 'PROCESSING')");
            rejects(connection, "insert into resume_versions (resume_id, version_number, origin, status) values ('" + first + "', 0, 'UPLOAD', 'PROCESSING')");
            rejects(connection, "insert into resume_versions (resume_id, version_number, origin, status) values ('" + first + "', 2, 'INVALID', 'PROCESSING')");
            rejects(connection, "insert into resume_versions (resume_id, version_number, origin, status) values ('" + first + "', 2, 'UPLOAD', 'READY')");
            rejects(connection, "insert into resume_versions (resume_id, version_number, origin, status, content_type) values ('" + first + "', 2, 'UPLOAD', 'PROCESSING', 'text/plain')");
            rejects(connection, "insert into resume_versions (resume_id, version_number, origin, status, file_size_bytes) values ('" + first + "', 2, 'UPLOAD', 'PROCESSING', 10485761)");
            rejects(connection, "insert into resume_versions (resume_id, version_number, origin, status, sha256_checksum) values ('" + first + "', 2, 'UPLOAD', 'PROCESSING', 'bad')");
            rejects(connection, "delete from resume_versions where id = '" + file + "'");
            return null;
        });
    }

    private static void rejects(Connection connection, String sql) throws SQLException {
        var savepoint = connection.setSavepoint();
        try {
            assertThatThrownBy(() -> {
                try (var statement = connection.createStatement()) { statement.executeUpdate(sql); }
            }).isInstanceOf(SQLException.class);
        } finally {
            connection.rollback(savepoint);
        }
    }
}
