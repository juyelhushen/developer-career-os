package com.developercareeros.api.security;

import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.identity.IdentityTestConfiguration.TestIdentityEmailSender;
import com.developercareeros.api.identity.service.EmailVerificationSender;
import com.developercareeros.api.identity.service.PasswordResetSender;
import com.developercareeros.api.identity.service.impl.ResendEmailSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles({"test", "dev"})
@SpringBootTest(properties = {
        "app.identity.email.api-key=",
        "app.identity.email.from-email=",
        "app.identity.email.frontend-base-url="
})
@AutoConfigureMockMvc
@Import(IdentityTestConfiguration.class)
class DevCorsIntegrationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ApplicationContext context;
    @Autowired private EmailVerificationSender verificationSender;
    @Autowired private PasswordResetSender resetSender;

    @Test
    void testProfileUsesIsolatedSenderWithoutResendConfiguration() {
        assertThat(verificationSender).isInstanceOf(TestIdentityEmailSender.class).isSameAs(resetSender);
        assertThat(context.getBeansOfType(ResendEmailSender.class)).isEmpty();
        verificationSender.sendVerificationEmail("recipient@example.test", "verification-test-token");
        resetSender.sendPasswordResetEmail("recipient@example.test", "reset-test-token");
        TestIdentityEmailSender sender = (TestIdentityEmailSender) verificationSender;
        assertThat(sender.verificationTokenFor("recipient@example.test")).isEqualTo("verification-test-token");
        assertThat(sender.resetTokenFor("recipient@example.test")).isEqualTo("reset-test-token");
        sender.clear();
    }

    @Test
    void allowsCredentialedPreflightFromLocalFrontend() throws Exception {
        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-xsrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    void rejectsOtherOriginsAndUnapprovedHeaders() throws Exception {
        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:5174")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "x-unapproved"))
                .andExpect(status().isForbidden());
    }
}
