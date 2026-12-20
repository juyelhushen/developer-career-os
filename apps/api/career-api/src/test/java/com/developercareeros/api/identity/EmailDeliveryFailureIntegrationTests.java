package com.developercareeros.api.identity;

import com.developercareeros.api.identity.service.EmailVerificationSender;
import com.developercareeros.api.identity.service.PasswordResetSender;
import com.developercareeros.api.identity.service.impl.ResendEmailSender.EmailDeliveryException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(EmailDeliveryFailureIntegrationTests.FailureConfiguration.class)
class EmailDeliveryFailureIntegrationTests {
    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void providerFailureDoesNotChangeGenericRegistrationAndRecoveryResponses() throws Exception {
        jdbc.update("merge into identity_roles (role_code, description, created_at) key(role_code) values (?, ?, ?)",
                "USER", "Standard user", Instant.now());
        String email = "test-" + UUID.randomUUID() + "@example.test";
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword@123\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("If the address is eligible, the registration request has been accepted."));
        mockMvc.perform(post("/api/v1/auth/resend-verification").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("If the account requires verification, instructions will be sent."));
        jdbc.update("update identity_users set status = 'ACTIVE' where normalized_email = ?", email);
        mockMvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("If an active account exists, password reset instructions will be sent."));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FailureConfiguration {
        @Bean
        FailingSender failingSender() {
            return new FailingSender();
        }
    }

    static class FailingSender implements EmailVerificationSender, PasswordResetSender {
        @Override
        public void sendVerificationEmail(String email, String rawToken) {
            throw new EmailDeliveryException();
        }

        @Override
        public void sendPasswordResetEmail(String email, String rawToken) {
            throw new EmailDeliveryException();
        }
    }
}
