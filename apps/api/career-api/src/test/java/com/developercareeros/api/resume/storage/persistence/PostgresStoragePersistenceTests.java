package com.developercareeros.api.resume.storage.persistence;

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
import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_IT", matches = "true")
@ActiveProfiles("postgres-it")
@SpringBootTest
@ContextConfiguration(initializers = PostgresIntegrationDatabaseGuard.class)
@Import(IdentityTestConfiguration.class)
@Transactional
class PostgresStoragePersistenceTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;
    @Autowired EntityManagerFactory entityManagerFactory;

    @Test
    void migrationExecutesAndHibernateValidatesSchema() {
        flyway.validate();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("8");
        assertThat(entityManagerFactory.isOpen()).isTrue();
    }

    @Test
    void databaseEnforcesOperationAndAttemptInvariants() {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            UUID user = UUID.randomUUID();
            UUID first = UUID.randomUUID();
            UUID second = UUID.randomUUID();
            UUID attempt = UUID.randomUUID();
            UUID otherAttempt = UUID.randomUUID();
            String checksum = "a".repeat(64);
            execute(connection, "insert into identity_users (id,email,normalized_email,status) values ('" + user
                    + "','" + user + "@example.test','" + user + "@example.test','PENDING_VERIFICATION')");
            String base = "insert into storage_operations (operation_id,owner_id,operation_type,status,request_fingerprint,format,expires_at) values ";
            execute(connection, base + "('" + first + "','" + user + "','UPLOAD','RESERVED','" + checksum + "','PDF',now())");
            execute(connection, base + "('" + second + "','" + user + "','UPLOAD','RESERVED','" + checksum + "','DOCX',now())");
            String addAttempt = "insert into storage_operation_attempts (attempt_id,operation_id,generation,destination_bucket,destination_key,state) values ";
            execute(connection, addAttempt + "('" + attempt + "','" + first + "',0,'bucket','key-a','PREPARED')");
            execute(connection, addAttempt + "('" + otherAttempt + "','" + second + "',0,'bucket','key-b','PREPARED')");
            rejects(connection, base + "('" + first + "','" + user + "','UPLOAD','RESERVED','" + checksum + "','PDF',now())");
            rejects(connection, addAttempt + "('" + UUID.randomUUID() + "','" + second + "',0,'bucket','key-a','PREPARED')");
            rejects(connection, "update storage_operations set operation_type='BAD' where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set status='BAD' where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set format='EXE' where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set request_fingerprint='BAD' where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set expected_checksum='" + "A".repeat(64) + "' where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set actual_checksum='bad' where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set size_bytes=0 where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set size_bytes=10485761 where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set lease_token='" + UUID.randomUUID() + "' where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set source_bucket='bucket' where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set operation_type='PROMOTION',source_bucket='b',source_key='k',source_version_id='null' where operation_id='" + first + "'");
            rejects(connection, "update storage_operations set status='COMPLETED',actual_checksum='" + checksum + "',size_bytes=1 where operation_id='" + first + "'");
            rejects(connection, "update storage_operation_attempts set state='BAD' where attempt_id='" + attempt + "'");
            rejects(connection, "update storage_operation_attempts set state='SELECTED' where attempt_id='" + attempt + "'");
            rejects(connection, "update storage_operation_attempts set observed_version_id='null' where attempt_id='" + attempt + "'");
            rejects(connection, "update storage_operation_attempts set observed_version_id=' ' where attempt_id='" + attempt + "'");
            rejects(connection, "update storage_operation_attempts set observed_version_id=E'\\t' where attempt_id='" + attempt + "'");
            rejects(connection, "update storage_operation_attempts set observed_checksum='bad' where attempt_id='" + attempt + "'");
            rejects(connection, "update storage_operation_attempts set observed_size_bytes=0 where attempt_id='" + attempt + "'");
            rejects(connection, "update storage_operation_attempts set observed_size_bytes=10485761 where attempt_id='" + attempt + "'");
            rejects(connection, "update storage_operations set status='COMPLETED',selected_attempt_id='" + attempt
                    + "',actual_checksum='" + checksum + "',size_bytes=1 where operation_id='" + first + "'");
            execute(connection, "update storage_operation_attempts set state='SELECTED',observed_version_id='version',observed_checksum='" + checksum
                    + "',observed_size_bytes=1 where attempt_id='" + attempt + "'");
            rejects(connection, "update storage_operations set status='COMPLETED',selected_attempt_id='" + attempt
                    + "',actual_checksum='" + checksum + "',size_bytes=1 where operation_id='" + second + "'");
            execute(connection, "update storage_operations set status='COMPLETED',selected_attempt_id='" + attempt
                    + "',actual_checksum='" + checksum + "',size_bytes=1 where operation_id='" + first + "'");
            rejects(connection, "update storage_operation_attempts set state='CLEANED' where attempt_id='" + attempt + "'");
            rejects(connection, "insert into storage_operation_attempts (attempt_id,operation_id,generation,destination_bucket,destination_key,state,observed_version_id,observed_size_bytes,observed_checksum) values ('"
                    + UUID.randomUUID() + "','" + first + "',0,'bucket','another','SELECTED','version',1,'" + checksum + "')");
            execute(connection, "insert into storage_operations (operation_id,owner_id,operation_type,status,request_fingerprint,format,expires_at,source_bucket,source_key,source_version_id) values ('"
                    + UUID.randomUUID() + "','" + user + "','PROMOTION','RESERVED','" + checksum + "','PDF',now(),'bucket','key','version')");
            return null;
        });
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) { statement.executeUpdate(sql); }
    }

    private static void rejects(Connection connection, String sql) throws SQLException {
        var savepoint = connection.setSavepoint();
        try {
            assertThatThrownBy(() -> execute(connection, sql)).isInstanceOf(SQLException.class);
        } finally {
            connection.rollback(savepoint);
        }
    }
}
