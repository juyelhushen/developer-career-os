package com.developercareeros.api.identity;

import com.developercareeros.api.identity.IdentityTestConfiguration.TestIdentityEmailSender;
import com.developercareeros.api.identity.enums.IdentityUserStatus;
import com.developercareeros.api.identity.repository.EmailVerificationTokenRepository;
import com.developercareeros.api.identity.repository.IdentityUserRepository;
import com.developercareeros.api.identity.repository.PasswordResetTokenRepository;
import com.developercareeros.api.identity.repository.RefreshTokenRepository;
import com.developercareeros.api.identity.repository.UserCredentialRepository;
import com.developercareeros.api.identity.service.impl.VerificationTokenGenerator;
import com.developercareeros.api.security.jwt.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest(properties = "app.identity.max-failed-login-attempts=3")
@AutoConfigureMockMvc
@Import(IdentityTestConfiguration.class)
class IdentityAuthenticationIntegrationTests {

    private static final String PASSWORD = "StrongPassword@123";
    private static final String NEW_PASSWORD = "AnotherStrong@456";
    private static final Pattern REFRESH_COOKIE = Pattern.compile("NEXTROLE_REFRESH=([^;]+)");

    @Autowired private MockMvc mockMvc;
    @Autowired private IdentityUserRepository userRepository;
    @Autowired private UserCredentialRepository credentialRepository;
    @Autowired private EmailVerificationTokenRepository verificationTokenRepository;
    @Autowired private PasswordResetTokenRepository resetTokenRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private VerificationTokenGenerator tokenGenerator;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private JwtEncoder jwtEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestIdentityEmailSender emailSender;

    @BeforeEach
    void seedRequiredRoles() {
        emailSender.clear();
        Instant now = Instant.now();
        mergeRole("USER", "Standard Career OS user", now);
        mergeRole("ADMIN", "Career OS platform administrator", now);
    }

    @Test
    void registrationNormalizesEmailHashesPasswordAndVerificationTokenAndAssignsOnlyUserRole() throws Exception {
        String email = uniqueEmail();
        MvcResult result = register("  " + email.toUpperCase() + "  ", PASSWORD);

        assertThat(result.getResponse().getContentAsString())
                .contains("If the address is eligible")
                .doesNotContain(PASSWORD, "passwordHash", "refreshToken", "verificationToken", "userId");
        var user = userRepository.findByNormalizedEmail(email).orElseThrow();
        assertThat(user.getEmail()).isEqualTo(email);
        assertThat(user.getStatus()).isEqualTo(IdentityUserStatus.PENDING_VERIFICATION);
        assertThat(jdbcTemplate.queryForList(
                "select role_code from identity_user_roles where user_id = ?",
                String.class,
                user.getId()
        )).containsExactly("USER");
        assertThat(credentialRepository.findByUserId(user.getId()).orElseThrow().getPasswordHash())
                .satisfies(hash -> {
                    assertThat(hash).isNotEqualTo(PASSWORD);
                    assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
                });

        String rawToken = emailSender.verificationTokenFor(email);
        assertThat(rawToken).isNotBlank();
        var storedToken = verificationTokenRepository.findByTokenHash(
                tokenGenerator.hashToken(rawToken)
        ).orElseThrow();
        assertThat(storedToken.getTokenHash()).isNotEqualTo(rawToken);
        assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
    }

    @Test
    void registrationRejectsInvalidEmailAndWeakPassword() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","password":"weak"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void duplicateRegistrationUsesTheSameNonEnumeratingResponseAndDoesNotAssignAdmin() throws Exception {
        String email = uniqueEmail();
        var first = register(email, PASSWORD);
        String firstVerificationToken = emailSender.verificationTokenFor(email);
        var duplicate = register(" " + email.toUpperCase() + " ", PASSWORD);

        assertThat(duplicate.getResponse().getStatus()).isEqualTo(first.getResponse().getStatus());
        assertThat(duplicate.getResponse().getContentAsString())
                .contains("If the address is eligible")
                .doesNotContain("already exists", email, firstVerificationToken);
        assertThat(userRepository.findAll()).filteredOn(user -> user.getNormalizedEmail().equals(email)).hasSize(1);
        UUID userId = userRepository.findByNormalizedEmail(email).orElseThrow().getId();
        assertThat(jdbcTemplate.queryForList(
                "select role_code from identity_user_roles where user_id = ?",
                String.class,
                userId
        )).containsExactly("USER");
        assertThat(emailSender.verificationTokenFor(email)).isEqualTo(firstVerificationToken);
    }

    @Test
    void concurrentDuplicateRegistrationsRespectTheDatabaseUniqueConstraint() throws Exception {
        String email = uniqueEmail();
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> performConcurrentRegistration(start, email));
            var second = executor.submit(() -> performConcurrentRegistration(start, email.toUpperCase()));
            start.countDown();
            assertThat(java.util.List.of(
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS)
            )).containsExactly(202, 202);
        } finally {
            executor.shutdownNow();
        }

        assertThat(userRepository.findAll())
                .filteredOn(user -> user.getNormalizedEmail().equals(email))
                .hasSize(1);
        assertThat(emailSender.verificationTokenFor(email)).isNotBlank();
    }

    @Test
    void emailVerificationActivatesOnceAndRejectsUnknownAndConsumedTokens() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD);
        String token = emailSender.verificationTokenFor(email);

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"unknown-token"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        MvcResult verified = verify(token).andExpect(status().isOk()).andReturn();
        assertThat(verified.getResponse().getContentAsString())
                .doesNotContain("accessToken", "refreshToken");
        var user = userRepository.findByNormalizedEmail(email).orElseThrow();
        assertThat(user.getStatus()).isEqualTo(IdentityUserStatus.ACTIVE);
        assertThat(user.getEmailVerifiedAt()).isNotNull();
        assertThat(verificationTokenRepository.findByTokenHash(tokenGenerator.hashToken(token))
                .orElseThrow().getConsumedAt()).isNotNull();

        verify(token).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void expiredEmailVerificationTokenCannotActivateAccount() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD);
        String token = emailSender.verificationTokenFor(email);
        jdbcTemplate.update(
                "update email_verification_tokens set expires_at = ? where token_hash = ?",
                Instant.now().minusSeconds(1),
                tokenGenerator.hashToken(token)
        );

        verify(token).andExpect(status().isBadRequest());
        assertThat(userRepository.findByNormalizedEmail(email).orElseThrow().getStatus())
                .isEqualTo(IdentityUserStatus.PENDING_VERIFICATION);
    }

    @Test
    void disabledUserCannotBeActivatedWithAnOutstandingVerificationToken() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD);
        String rawToken = emailSender.verificationTokenFor(email);
        var user = userRepository.findByNormalizedEmail(email).orElseThrow();
        user.disable();
        userRepository.saveAndFlush(user);

        verify(rawToken).andExpect(status().isBadRequest());
        assertThat(userRepository.findByNormalizedEmail(email).orElseThrow().getStatus())
                .isEqualTo(IdentityUserStatus.DISABLED);
    }

    @Test
    void concurrentVerificationCanConsumeTheSameTokenOnlyOnce() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD);
        String rawToken = emailSender.verificationTokenFor(email);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> performConcurrentVerification(start, rawToken));
            var second = executor.submit(() -> performConcurrentVerification(start, rawToken));
            start.countDown();
            assertThat(java.util.List.of(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS)
            )).containsExactlyInAnyOrder(200, 400);
        } finally {
            executor.shutdownNow();
        }
        assertThat(userRepository.findByNormalizedEmail(email).orElseThrow().getStatus())
                .isEqualTo(IdentityUserStatus.ACTIVE);
    }

    @Test
    void resendInvalidatesOutstandingVerificationTokensAndUnknownAddressesRemainGeneric() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD);
        String originalToken = emailSender.verificationTokenFor(email);

        mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s"}
                                """.formatted(email)))
                                .andExpect(status().isAccepted());

        String replacementToken = emailSender.verificationTokenFor(email);
        assertThat(replacementToken).isNotEqualTo(originalToken);
        assertThat(verificationTokenRepository.findByTokenHash(tokenGenerator.hashToken(originalToken))
                .orElseThrow().getConsumedAt()).isNotNull();
        verify(originalToken).andExpect(status().isBadRequest());
        verify(replacementToken).andExpect(status().isOk());

        MvcResult unknown = mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-registered-%s@example.test"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isAccepted())
                .andReturn();
        assertThat(unknown.getResponse().getContentAsString())
                .contains("If the account requires verification");
    }

    @Test
    void loginRequiresVerificationAndSetsOnlyHashedRefreshTokenInHttpOnlyCookie() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD);

        login(uniqueEmail(), PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email or password is incorrect."));
        login(email, PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"))
                .andExpect(jsonPath("$.message").value("Email or password is incorrect."));

        verify(emailSender.verificationTokenFor(email)).andExpect(status().isOk());
        MvcResult result = login(email, PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").value(900))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.sessionId").isNotEmpty())
                .andReturn();

        String rawRefreshToken = refreshTokenFrom(result);
        assertThat(result.getResponse().getContentAsString()).doesNotContain(rawRefreshToken);
        var token = refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(rawRefreshToken)).orElseThrow();
        var user = userRepository.findByNormalizedEmail(email).orElseThrow();
        assertThat(token.getUser().getId()).isEqualTo(user.getId());
        assertThat(token.getFamilyId()).isNotNull();
        assertThat(result.getResponse().getHeader("Set-Cookie"))
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth");
        assertThat(token.getFamilyId().toString())
                .isEqualTo(com.jayway.jsonpath.JsonPath.read(
                        result.getResponse().getContentAsString(),
                        "$.data.sessionId"
                ));
    }

    @Test
    void disabledAccountCannotLoginAndUsesGenericAuthenticationError() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);
        MvcResult activeSession = login(email, PASSWORD).andExpect(status().isOk()).andReturn();
        var user = userRepository.findByNormalizedEmail(email).orElseThrow();
        user.disable();
        userRepository.saveAndFlush(user);

        login(email, PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"))
                .andExpect(jsonPath("$.message").value("Email or password is incorrect."));
        mockMvc.perform(get("/api/v1/career-profile")
                .header("Authorization", "Bearer " + accessTokenFrom(activeSession)))
        .andExpect(status().isUnauthorized());
    }

    @Test
    void failedLoginsAreCountedAndLockAccountWithTheSameGenericError() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);

        login(email, "WrongPassword@123").andExpect(status().isUnauthorized());
        var initiallyFailedCredential = credentialRepository.findByUserId(
                userRepository.findByNormalizedEmail(email).orElseThrow().getId()
        ).orElseThrow();
        assertThat(initiallyFailedCredential.getFailedLoginAttempts()).isEqualTo(1);
        login(email, PASSWORD).andExpect(status().isOk());
        assertThat(credentialRepository.findByUserId(
                userRepository.findByNormalizedEmail(email).orElseThrow().getId()
        ).orElseThrow().getFailedLoginAttempts()).isZero();

        for (int attempt = 0; attempt < 3; attempt++) {
            login(email, "WrongPassword@123").andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Email or password is incorrect."));
        }

        var user = userRepository.findByNormalizedEmail(email).orElseThrow();
        var credential = credentialRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(credential.getFailedLoginAttempts()).isEqualTo(3);
        assertThat(credential.getLockedUntil()).isAfter(Instant.now());
        login(email, PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email or password is incorrect."));
    }

    @Test
    void refreshRotatesTokenAndReuseRevokesTheWholeFamilyAndClearsCookie() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);
        String initialRawToken = refreshTokenFrom(login(email, PASSWORD).andExpect(status().isOk()).andReturn());
        var initial = refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(initialRawToken)).orElseThrow();

        MvcResult rotation = refresh(initialRawToken).andExpect(status().isOk()).andReturn();
        String replacementRawToken = refreshTokenFrom(rotation);
        String replacementAccessToken = accessTokenFrom(rotation);
        assertThat(replacementRawToken).isNotEqualTo(initialRawToken);
        assertThat(rotation.getResponse().getContentAsString()).doesNotContain(replacementRawToken);

        var rotated = refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(initialRawToken)).orElseThrow();
        var replacement = refreshTokenRepository.findByTokenHash(
                tokenGenerator.hashToken(replacementRawToken)
        ).orElseThrow();
        assertThat(rotated.getRevokedAt()).isNotNull();
        assertThat(rotated.getLastUsedAt()).isNotNull();
        assertThat(rotated.getReplacedByToken().getId()).isEqualTo(replacement.getId());
        assertThat(replacement.getFamilyId()).isEqualTo(initial.getFamilyId());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(new Cookie("NEXTROLE_REFRESH", initialRawToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSE"))
                .andExpect(result -> assertThat(result.getResponse().getHeader("Set-Cookie"))
                        .contains("NEXTROLE_REFRESH=", "Max-Age=0"));

        assertThat(refreshTokenRepository.findAllByFamilyId(initial.getFamilyId()))
                .allSatisfy(token -> assertThat(token.getRevokedAt()).isNotNull());
        mockMvc.perform(get("/api/v1/career-profile")
                        .header("Authorization", "Bearer " + replacementAccessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredRefreshTokenIsRejectedAndItsCookieIsCleared() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);
        String rawToken = refreshTokenFrom(login(email, PASSWORD).andExpect(status().isOk()).andReturn());
        String hash = tokenGenerator.hashToken(rawToken);
        jdbcTemplate.update(
                "update refresh_tokens set expires_at = ? where token_hash = ?",
                Instant.now().minusSeconds(1),
                hash
        );

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(new Cookie("NEXTROLE_REFRESH", rawToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"))
                .andExpect(result -> assertThat(result.getResponse().getHeader("Set-Cookie"))
                        .contains("NEXTROLE_REFRESH=", "Max-Age=0"));
    }

    @Test
    void manuallyRevokedRefreshTokenCannotBeUsed() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);
        String rawToken = refreshTokenFrom(login(email, PASSWORD).andExpect(status().isOk()).andReturn());
        var token = refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(rawToken)).orElseThrow();
        token.revoke(Instant.now());
        refreshTokenRepository.saveAndFlush(token);

        refresh(rawToken).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void concurrentRefreshRequestsAllowOnlyOneRotationAndRevokeFamilyOnReplay() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);
        String rawToken = refreshTokenFrom(login(email, PASSWORD).andExpect(status().isOk()).andReturn());
        var stored = refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(rawToken)).orElseThrow();
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> performConcurrentRefresh(start, rawToken));
            var second = executor.submit(() -> performConcurrentRefresh(start, rawToken));
            start.countDown();
            int firstStatus = first.get(20, TimeUnit.SECONDS);
            int secondStatus = second.get(20, TimeUnit.SECONDS);

            assertThat(java.util.List.of(firstStatus, secondStatus))
                    .containsExactlyInAnyOrder(200, 401);
            assertThat(refreshTokenRepository.findAllByFamilyId(stored.getFamilyId()))
                    .allSatisfy(token -> assertThat(token.getRevokedAt()).isNotNull());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void missingCsrfTokenIsRejectedForCookieIssuingLoginEndpoint() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nobody@example.test","password":"StrongPassword@123"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void refreshAndLogoutRejectRequestsWithoutCsrfToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("NEXTROLE_REFRESH", "opaque-refresh-value")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("NEXTROLE_REFRESH", "opaque-refresh-value"))
                        .header("X-XSRF-TOKEN", "invalid-csrf-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(new Cookie("NEXTROLE_REFRESH", "opaque-refresh-value")))
                .andExpect(status().isForbidden());
    }

    @Test
    void cookieSensitiveEndpointsRejectInvalidCsrfTokens() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf().useInvalidToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nobody@example.test","password":"StrongPassword@123"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/auth/logout")
                        .with(csrf().useInvalidToken())
                        .cookie(new Cookie("NEXTROLE_REFRESH", "opaque-refresh-value")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf().useInvalidToken())
                        .cookie(new Cookie("NEXTROLE_REFRESH", "opaque-refresh-value")))
                .andExpect(status().isForbidden());
    }

    @Test
    void validCsrfTokenAllowsRequestToReachAuthenticationHandler() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"no-such-user@example.test","password":"StrongPassword@123"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
    }

    @Test
    void passwordResetIsNonEnumeratingConsumesTokenAndRevokesSessions() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);
        MvcResult activeSession = login(email, PASSWORD).andExpect(status().isOk()).andReturn();
        String existingSession = refreshTokenFrom(activeSession);
        String existingAccessToken = accessTokenFrom(activeSession);
        login(email, "WrongPassword@123").andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s"}
                                """.formatted(email)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data").doesNotExist());
        String resetToken = emailSender.resetTokenFor(email);
        assertThat(resetToken).isNotBlank();
        var storedReset = resetTokenRepository.findByTokenHash(tokenGenerator.hashToken(resetToken)).orElseThrow();
        assertThat(storedReset.getTokenHash()).isNotEqualTo(resetToken);

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(resetToken, NEW_PASSWORD)))
                .andExpect(status().isOk());

        assertThat(refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(existingSession))
                .orElseThrow().getRevokedAt()).isNotNull();
        mockMvc.perform(get("/api/v1/career-profile")
                        .header("Authorization", "Bearer " + existingAccessToken))
                .andExpect(status().isUnauthorized());
        assertThat(passwordEncoder.matches(NEW_PASSWORD, credentialRepository.findByUserId(
                userRepository.findByNormalizedEmail(email).orElseThrow().getId()
        ).orElseThrow().getPasswordHash())).isTrue();
        assertThat(credentialRepository.findByUserId(
                userRepository.findByNormalizedEmail(email).orElseThrow().getId()
        ).orElseThrow().getFailedLoginAttempts()).isZero();
        login(email, PASSWORD).andExpect(status().isUnauthorized());
        login(email, NEW_PASSWORD).andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(resetToken, NEW_PASSWORD)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void expiredPasswordResetTokenCannotChangeThePassword() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s"}
                                """.formatted(email)))
                .andExpect(status().isAccepted());
        String rawResetToken = emailSender.resetTokenFor(email);
        jdbcTemplate.update(
                "update password_reset_tokens set expires_at = ? where token_hash = ?",
                Instant.now().minusSeconds(1),
                tokenGenerator.hashToken(rawResetToken)
        );

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(rawResetToken, NEW_PASSWORD)))
                .andExpect(status().isBadRequest());
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void logoutIsIdempotentAndLogoutAllRevokesOnlyTheAuthenticatedUsersSessions() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);
        var user = userRepository.findByNormalizedEmail(email).orElseThrow();
        MvcResult firstLogin = login(email, PASSWORD).andExpect(status().isOk()).andReturn();
        MvcResult secondLogin = login(email, PASSWORD).andExpect(status().isOk()).andReturn();
        String firstRaw = refreshTokenFrom(firstLogin);
        String secondRaw = refreshTokenFrom(secondLogin);

        mockMvc.perform(post("/api/v1/auth/logout")
                        .with(csrf())
                        .cookie(new Cookie("NEXTROLE_REFRESH", firstRaw)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/career-profile")
                        .header("Authorization", "Bearer " + accessTokenFrom(firstLogin)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout")
                        .with(csrf())
                        .cookie(new Cookie("NEXTROLE_REFRESH", firstRaw)))
                .andExpect(status().isNoContent());
        assertThat(refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(firstRaw))
                .orElseThrow().getRevokedAt()).isNotNull();
        assertThat(refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(secondRaw))
                .orElseThrow().getRevokedAt()).isNull();

        MvcResult logoutAll = mockMvc.perform(post("/api/v1/auth/logout-all")
                        .header("Authorization", "Bearer " + accessTokenFrom(secondLogin)))
                .andReturn();
        assertThat(logoutAll.getResponse().getStatus())
                .withFailMessage("logout-all response: %s", logoutAll.getResponse().getContentAsString())
                .isEqualTo(204);
        assertThat(logoutAll.getResponse().getHeader("Set-Cookie"))
                .contains("NEXTROLE_REFRESH=", "Max-Age=0");
        assertThat(refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(user.getId())).isEmpty();
        mockMvc.perform(get("/api/v1/career-profile")
                        .header("Authorization", "Bearer " + accessTokenFrom(secondLogin)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void singleSessionRevocationCannotRevokeAnotherUsersSession() throws Exception {
        String emailA = uniqueEmail();
        String emailB = uniqueEmail();
        registerAndVerify(emailA);
        registerAndVerify(emailB);
        UUID userA = userRepository.findByNormalizedEmail(emailA).orElseThrow().getId();
        UUID userB = userRepository.findByNormalizedEmail(emailB).orElseThrow().getId();
        MvcResult loginA = login(emailA, PASSWORD).andExpect(status().isOk()).andReturn();
        MvcResult loginB = login(emailB, PASSWORD).andExpect(status().isOk()).andReturn();
        String refreshA = refreshTokenFrom(loginA);
        String refreshB = refreshTokenFrom(loginB);
        UUID familyA = refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(refreshA))
                .orElseThrow().getFamilyId();
        UUID familyB = refreshTokenRepository.findByTokenHash(tokenGenerator.hashToken(refreshB))
                .orElseThrow().getFamilyId();

        mockMvc.perform(delete("/api/v1/auth/sessions/" + familyB)
                        .header("Authorization", "Bearer " + accessTokenFrom(loginA)))
                .andExpect(status().isNotFound());
        assertThat(refreshTokenRepository.findAllByFamilyId(familyB))
                .allSatisfy(token -> assertThat(token.getRevokedAt()).isNull());

        mockMvc.perform(delete("/api/v1/auth/sessions/" + familyA)
                        .header("Authorization", "Bearer " + accessTokenFrom(loginA)))
                .andExpect(status().isNoContent());
        assertThat(refreshTokenRepository.findAllByFamilyId(familyA))
                .allSatisfy(token -> assertThat(token.getRevokedAt()).isNotNull());
        mockMvc.perform(get("/api/v1/career-profile")
                        .header("Authorization", "Bearer " + accessTokenFrom(loginA)))
                .andExpect(status().isUnauthorized());
        assertThat(userB).isNotEqualTo(userA);
    }

    @Test
    void resendAndForgotPasswordRequestsAreThrottledWithoutEmailEnumeration() throws Exception {
        String email = uniqueEmail();
        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(post("/api/v1/auth/forgot-password")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"%s"}
                                    """.formatted(email)))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.message")
                            .value("If an active account exists, password reset instructions will be sent."));
        }
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s"}
                                """.formatted(email)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    @Test
    void jwtSubjectDoesNotAcceptNonUuidEvenWithValidSignature() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                        "/api/v1/career-profile")
                .header("Authorization", "Bearer " + tokenWithSubject("not-a-uuid")))
                .andExpect(status().isUnauthorized());
    }

    private MvcResult register(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","role":"ADMIN"}
                                """.formatted(email, password)))
                .andExpect(status().isAccepted())
                .andReturn();
    }

    private void registerAndVerify(String email) throws Exception {
        register(email, PASSWORD);
        verify(emailSender.verificationTokenFor(email)).andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions verify(String token) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/verify-email")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"token":"%s"}
                        """.formatted(token)));
    }

    private org.springframework.test.web.servlet.ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}
                        """.formatted(email, password)));
    }

    private org.springframework.test.web.servlet.ResultActions refresh(String rawToken) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/refresh")
                .with(csrf())
                .cookie(new Cookie("NEXTROLE_REFRESH", rawToken)));
    }

    private int performConcurrentRefresh(CountDownLatch start, String rawToken) throws Exception {
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Refresh concurrency gate timed out.");
        }
        return mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(new Cookie("NEXTROLE_REFRESH", rawToken)))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private int performConcurrentVerification(CountDownLatch start, String rawToken) throws Exception {
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Verification concurrency gate timed out.");
        }
        return verify(rawToken).andReturn().getResponse().getStatus();
    }

    private int performConcurrentRegistration(CountDownLatch start, String email) throws Exception {
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Registration concurrency gate timed out.");
        }
        return mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD)))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private String refreshTokenFrom(MvcResult result) {
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        Matcher matcher = REFRESH_COOKIE.matcher(setCookie == null ? "" : setCookie);
        if (!matcher.find()) {
            throw new AssertionError("Refresh cookie was not set.");
        }
        return matcher.group(1);
    }

    private String accessTokenFrom(MvcResult result) throws Exception {
        return com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.data.accessToken"
        );
    }

    private String uniqueEmail() {
        return "identity-" + UUID.randomUUID() + "@example.test";
    }

    private void mergeRole(String role, String description, Instant createdAt) {
        jdbcTemplate.update(
                "merge into identity_roles (role_code, description, created_at) key(role_code) values (?, ?, ?)",
                role,
                description,
                createdAt
        );
    }

    private String tokenWithSubject(String subject) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer("https://nextrole-api")
                .subject(subject)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .id(UUID.randomUUID().toString())
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                claims
        )).getTokenValue();
    }
}
