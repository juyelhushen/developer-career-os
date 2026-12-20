package com.developercareeros.api.identity;

import com.developercareeros.api.identity.enums.IdentityUserStatus;
import com.developercareeros.api.identity.repository.EmailVerificationTokenRepository;
import com.developercareeros.api.identity.repository.IdentityUserRepository;
import com.developercareeros.api.identity.service.impl.VerificationTokenGenerator;
import com.developercareeros.api.identity.service.impl.DevelopmentVerificationSender;
import com.developercareeros.api.identity.service.AfterCommitExecutor;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("dev")
@SpringBootTest(properties = {
        "app.identity.email.api-key=",
        "app.identity.email.from-email=",
        "app.identity.email.frontend-base-url="
})
@AutoConfigureMockMvc
class DevelopmentVerificationIntegrationTests {
    private static final String PASSWORD = "StrongPassword@123";
    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private IdentityUserRepository users;
    @Autowired private EmailVerificationTokenRepository tokens;
    @Autowired private VerificationTokenGenerator generator;
    private final Logger verificationLogger = (Logger) LoggerFactory.getLogger(DevelopmentVerificationSender.class);
    private ListAppender<ILoggingEvent> verificationLogs;
    private boolean originalAdditivity;

    @BeforeEach
    void seedRole() {
        originalAdditivity = verificationLogger.isAdditive();
        verificationLogger.setAdditive(false);
        verificationLogs = new ListAppender<>();
        verificationLogs.start();
        verificationLogger.addAppender(verificationLogs);
        jdbc.update("merge into identity_roles (role_code, description, created_at) key(role_code) values (?, ?, ?)",
                "USER", "Standard user", Instant.now());
    }

    @AfterEach
    void restoreLogger() {
        verificationLogger.detachAppender(verificationLogs);
        verificationLogger.setAdditive(originalAdditivity);
        verificationLogs.stop();
    }

    @Test
    void registrationResendAndVerificationPreserveSecurity() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String registration = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("If the address is eligible, the registration request has been accepted."))
                .andReturn().getResponse().getContentAsString();
        assertThat(users.findByNormalizedEmail(email).orElseThrow().getStatus()).isEqualTo(IdentityUserStatus.PENDING_VERIFICATION);
        mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized());
        String first = readToken(email);
        assertThat(registration).doesNotContain(first, email, PASSWORD);
        assertThat(tokens.findByTokenHash(generator.hashToken(first))).isPresent();
        assertThat(tokens.findByTokenHash(first)).isEmpty();
        String resend = mvc.perform(post("/api/v1/auth/resend-verification").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("If the account requires verification, instructions will be sent."))
                .andReturn().getResponse().getContentAsString();
        String second = readToken(email);
        assertThat(resend).doesNotContain(first, second, email, PASSWORD);
        assertThat(second).isNotEqualTo(first);
        verify(first).andExpect(status().isBadRequest());
        verify("invalid-token").andExpect(status().isBadRequest());
        verify(second).andExpect(status().isOk());
        assertThat(users.findByNormalizedEmail(email).orElseThrow().getStatus()).isEqualTo(IdentityUserStatus.ACTIVE);
        verify(second).andExpect(status().isBadRequest());
        Logger logger = (Logger) LoggerFactory.getLogger(AfterCommitExecutor.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            mvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\"}"))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.message").value("If an active account exists, password reset instructions will be sent."));
            assertThat(appender.list).hasSize(1);
            assertThat(appender.list.getFirst().getFormattedMessage())
                    .contains("PasswordResetDeliveryUnavailableException").doesNotContain(email, PASSWORD, first, second);
            assertThat(appender.list.getFirst().getThrowableProxy()).isNull();
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void rejectsExpiredTokensAndPreservesThrottling() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isAccepted());
        String token = readToken(email);
        jdbc.update("update email_verification_tokens set expires_at = ? where token_hash = ?",
                Instant.now().minusSeconds(1), generator.hashToken(token));
        verify(token).andExpect(status().isBadRequest());
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/v1/auth/resend-verification").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\"}")).andExpect(status().isAccepted());
        }
        mvc.perform(post("/api/v1/auth/resend-verification").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}")).andExpect(status().isTooManyRequests());
    }

    private String readToken(String email) {
        ILoggingEvent event = verificationLogs.list.getLast();
        assertThat(event.getArgumentArray()).hasSize(2);
        assertThat(event.getArgumentArray()[0]).isEqualTo(email);
        assertThat(event.getArgumentArray()[1]).isInstanceOf(String.class);
        return (String) event.getArgumentArray()[1];
    }

    private org.springframework.test.web.servlet.ResultActions verify(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}"));
    }
}
