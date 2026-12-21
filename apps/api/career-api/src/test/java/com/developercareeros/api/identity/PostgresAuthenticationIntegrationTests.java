package com.developercareeros.api.identity;

import com.developercareeros.api.identity.entity.EmailVerificationToken;
import com.developercareeros.api.identity.entity.IdentityUser;
import com.developercareeros.api.identity.entity.IdentityUserRole;
import com.developercareeros.api.identity.entity.PasswordResetToken;
import com.developercareeros.api.identity.entity.RefreshToken;
import com.developercareeros.api.identity.entity.UserCredential;
import com.developercareeros.api.identity.enums.IdentityUserStatus;
import com.developercareeros.api.identity.exception.InvalidCredentialsException;
import com.developercareeros.api.identity.exception.InvalidIdentityTokenException;
import com.developercareeros.api.identity.exception.RefreshTokenReuseException;
import com.developercareeros.api.identity.repository.EmailVerificationTokenRepository;
import com.developercareeros.api.identity.repository.IdentityRoleRepository;
import com.developercareeros.api.identity.repository.IdentityUserRepository;
import com.developercareeros.api.identity.repository.IdentityUserRoleRepository;
import com.developercareeros.api.identity.repository.PasswordResetTokenRepository;
import com.developercareeros.api.identity.repository.RefreshTokenRepository;
import com.developercareeros.api.identity.repository.UserCredentialRepository;
import com.developercareeros.api.identity.service.IdentityAuthService;
import com.developercareeros.api.identity.IdentityTestConfiguration.TestIdentityEmailSender;
import com.developercareeros.api.identity.service.impl.VerificationTokenGenerator;
import org.flywaydb.core.Flyway;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_IT", matches = "true")
@ActiveProfiles("postgres-it")
@SpringBootTest
@ContextConfiguration(initializers = PostgresIntegrationDatabaseGuard.class)
@Import(IdentityTestConfiguration.class)
class PostgresAuthenticationIntegrationTests {

    private static final String PASSWORD = "StrongPassword@123";
    private static final String REPLACEMENT_PASSWORD = "AnotherStrong@456";
    private static final int LOCKOUT_THRESHOLD = 3;

    @Autowired private Flyway flyway;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private IdentityUserRepository userRepository;
    @Autowired private UserCredentialRepository credentialRepository;
    @Autowired private IdentityRoleRepository roleRepository;
    @Autowired private IdentityUserRoleRepository userRoleRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private EmailVerificationTokenRepository verificationTokenRepository;
    @Autowired private PasswordResetTokenRepository resetTokenRepository;
    @Autowired private IdentityAuthService authService;
    @Autowired private TestIdentityEmailSender emailSender;
    @Autowired private VerificationTokenGenerator tokenGenerator;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private EntityManagerFactory entityManagerFactory;

    @Test
    void allFlywayMigrationsApplyAndHibernateValidatesTheMigratedSchema() {
        assertThat(entityManagerFactory).isNotNull();
        assertThat(flyway.info().current()).isNotNull();
        flyway.validate();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("7");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from flyway_schema_history where success = false",
                Integer.class
        )).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from flyway_schema_history where success = true and version in ('1', '3', '4', '5')",
                Integer.class
        )).isEqualTo(4);
    }

    @Test
    void postgresPersistsIdentityMappingsAndEnforcesNormalizedEmailUniqueness() {
        String email = uniqueEmail();
        IdentityUser user = transactionTemplate.execute(status -> {
            IdentityUser created = userRepository.saveAndFlush(new IdentityUser(email));
            UserCredential credential = credentialRepository.saveAndFlush(
                    new UserCredential(created, passwordEncoder.encode(PASSWORD))
            );
            var userRole = userRoleRepository.saveAndFlush(
                    new IdentityUserRole(created, roleRepository.findByRoleCode("USER").orElseThrow())
            );
            var verification = verificationTokenRepository.saveAndFlush(
                    new EmailVerificationToken(created, tokenGenerator.hashToken(UUID.randomUUID().toString()),
                            Instant.now().plusSeconds(600))
            );
            var reset = resetTokenRepository.saveAndFlush(
                    new PasswordResetToken(created, tokenGenerator.hashToken(UUID.randomUUID().toString()),
                            Instant.now().plusSeconds(600))
            );

            UUID family = UUID.randomUUID();
            RefreshToken original = refreshTokenRepository.saveAndFlush(
                    new RefreshToken(created, tokenGenerator.hashToken(UUID.randomUUID().toString()), family,
                            Instant.now().plusSeconds(3600))
            );
            RefreshToken replacement = refreshTokenRepository.saveAndFlush(
                    new RefreshToken(created, tokenGenerator.hashToken(UUID.randomUUID().toString()), family,
                            Instant.now().plusSeconds(3600))
            );
            original.rotate(replacement, Instant.now());
            refreshTokenRepository.flush();

            assertThat(credential.getUserId()).isEqualTo(created.getId());
            assertThat(userRoleRepository.existsByUserIdAndRoleRoleCode(created.getId(), "USER")).isTrue();
            assertThat(userRole.getAssignedAt()).isNotNull();
            assertThat(verificationTokenRepository.findByTokenHash(verification.getTokenHash())).isPresent();
            assertThat(resetTokenRepository.findByTokenHash(reset.getTokenHash())).isPresent();
            assertThat(refreshTokenRepository.findByTokenHash(original.getTokenHash()).orElseThrow()
                    .getReplacedByToken().getId()).isEqualTo(replacement.getId());
            assertThat(created.getStatus()).isEqualTo(IdentityUserStatus.PENDING_VERIFICATION);
            return created;
        });

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status ->
                userRepository.saveAndFlush(new IdentityUser(email.toUpperCase()))))
                .isInstanceOf(RuntimeException.class);
        assertThat(userRepository.findByNormalizedEmail(email)).isPresent();

        transactionTemplate.executeWithoutResult(status -> userRepository.deleteById(user.getId()));
    }

    @Test
    void postgresRefreshRotationSerializesConcurrentReplayAndRevokesFamilyAtomically() throws Exception {
        IdentityUser user = createActiveUser(uniqueEmail());
        var initialSession = authService.login(user.getEmail(), PASSWORD);
        String initialRawToken = initialSession.rawRefreshToken();
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> tryRefresh(start, initialRawToken));
            var second = executor.submit(() -> tryRefresh(start, initialRawToken));
            start.countDown();
            List<Boolean> results = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));

            assertThat(results).containsExactlyInAnyOrder(true, false);
            var family = refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(initialRawToken))
                    .orElseThrow().getFamilyId();
            List<RefreshToken> tokens = refreshTokenRepository.findAllByFamilyId(family);
            assertThat(tokens).hasSize(2).allSatisfy(token -> assertThat(token.getRevokedAt()).isNotNull());
            assertThat(tokens).filteredOn(token -> token.getReplacedByToken() != null).hasSize(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void postgresSerializesSimultaneousPasswordResetConsumptionAndRevokesSessions() throws Exception {
        IdentityUser user = createActiveUser(uniqueEmail());
        var session = authService.login(user.getEmail(), PASSWORD);
        authService.forgotPassword(user.getEmail(), "postgres-it:" + UUID.randomUUID());
        String resetToken = emailSender.resetTokenFor(user.getEmail());
        assertThat(resetToken).isNotBlank();

        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> tryReset(start, resetToken));
            var second = executor.submit(() -> tryReset(start, resetToken));
            start.countDown();
            assertThat(List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        } finally {
            executor.shutdownNow();
        }

        assertThat(resetTokenRepository.findByTokenHash(tokenGenerator.hashToken(resetToken))
                .orElseThrow().getConsumedAt()).isNotNull();
        var credential = credentialRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(passwordEncoder.matches(REPLACEMENT_PASSWORD, credential.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches(PASSWORD, credential.getPasswordHash())).isFalse();
        assertThat(refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(user.getId())).isEmpty();
        assertThatThrownBy(() -> authService.refresh(session.rawRefreshToken()))
                .isInstanceOf(InvalidIdentityTokenException.class);
    }

    @Test
    void postgresConcurrentFailedLoginsCannotBypassLockoutThreshold() throws Exception {
        IdentityUser user = createActiveUser(uniqueEmail());
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(8);
        try {
            List<java.util.concurrent.Future<Boolean>> attempts = new ArrayList<>();
            for (int index = 0; index < 8; index++) {
                attempts.add(executor.submit(() -> tryLogin(start, user.getEmail(), "WrongPassword@123")));
            }
            start.countDown();
            for (var attempt : attempts) {
                assertThat(attempt.get(30, TimeUnit.SECONDS)).isFalse();
            }
        } finally {
            executor.shutdownNow();
        }

        var credential = credentialRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(credential.getFailedLoginAttempts()).isEqualTo(LOCKOUT_THRESHOLD);
        assertThat(credential.getLockedUntil()).isAfter(Instant.now());
        assertThatThrownBy(() -> authService.login(user.getEmail(), PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThat(credentialRepository.findByUserId(user.getId()).orElseThrow().getFailedLoginAttempts())
                .isEqualTo(LOCKOUT_THRESHOLD);
    }

    @Test
    void activeSessionLookupLatencyIsMeasuredAndUsesTheSessionIndex() {
        IdentityUser user = createActiveUser(uniqueEmail());
        var session = authService.login(user.getEmail(), PASSWORD);
        UUID familyId = session.response().sessionId();

        List<Long> samples = new ArrayList<>();
        for (int index = 0; index < 100; index++) {
            long started = System.nanoTime();
            boolean active = refreshTokenRepository
                    .existsByUser_IdAndFamilyIdAndUser_StatusAndRevokedAtIsNullAndExpiresAtAfter(
                            user.getId(), familyId, IdentityUserStatus.ACTIVE, Instant.now()
                    );
            samples.add(System.nanoTime() - started);
            assertThat(active).isTrue();
        }
        samples.sort(Comparator.naturalOrder());
        long p50Micros = TimeUnit.NANOSECONDS.toMicros(samples.get(49));
        long p95Micros = TimeUnit.NANOSECONDS.toMicros(samples.get(94));
        System.getLogger(getClass().getName()).log(
                System.Logger.Level.INFO,
                "PostgreSQL active-session lookup latency: p50={0}us, p95={1}us (100 calls)",
                p50Micros,
                p95Micros
        );
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from pg_indexes
                where schemaname = current_schema()
                  and indexname = 'idx_refresh_tokens_active_session_lookup'
                """, Integer.class)).isEqualTo(1);
    }

    private IdentityUser createActiveUser(String email) {
        return transactionTemplate.execute(status -> {
            IdentityUser user = new IdentityUser(email);
            user.activate(Instant.now());
            user = userRepository.saveAndFlush(user);
            credentialRepository.saveAndFlush(new UserCredential(user, passwordEncoder.encode(PASSWORD)));
            return user;
        });
    }

    private boolean tryRefresh(CountDownLatch start, String rawToken) throws Exception {
        await(start);
        try {
            authService.refresh(rawToken);
            return true;
        } catch (RefreshTokenReuseException | InvalidIdentityTokenException exception) {
            return false;
        }
    }

    private boolean tryReset(CountDownLatch start, String rawToken) throws Exception {
        await(start);
        try {
            authService.resetPassword(rawToken, REPLACEMENT_PASSWORD);
            return true;
        } catch (InvalidIdentityTokenException exception) {
            return false;
        }
    }

    private boolean tryLogin(CountDownLatch start, String email, String password) throws Exception {
        await(start);
        try {
            authService.login(email, password);
            return true;
        } catch (InvalidCredentialsException exception) {
            return false;
        }
    }

    private static void await(CountDownLatch start) throws InterruptedException {
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("PostgreSQL concurrency gate timed out.");
        }
    }

    private static String uniqueEmail() {
        return "postgres-it-" + UUID.randomUUID() + "@example.test";
    }
}
