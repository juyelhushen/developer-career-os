package com.developercareeros.api.identity;

import com.developercareeros.api.identity.config.IdentityProperties;
import com.developercareeros.api.identity.service.EmailVerificationSender;
import com.developercareeros.api.identity.service.PasswordResetSender;
import com.developercareeros.api.identity.service.impl.ResendEmailSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles({"dev", "resend"})
@SpringBootTest(properties = {
        "spring.config.import=file:src/main/resources/application-dev.yaml",
        "app.identity.email.api-key=test-key",
        "app.identity.email.from-email=sender@example.test",
        "app.identity.email.frontend-base-url=http://localhost:5173"
})
@AutoConfigureMockMvc
class ResendDevelopmentIntegrationTests {
    @Autowired private EmailVerificationSender verificationSender;
    @Autowired private PasswordResetSender resetSender;
    @Autowired private IdentityProperties identityProperties;
    @Autowired private MockMvc mockMvc;

    @Test
    void selectsResendAndRetainsDevelopmentCookieCorsAndCsrfRules() throws Exception {
        assertThat(verificationSender).isInstanceOf(ResendEmailSender.class).isSameAs(resetSender);
        assertThat(identityProperties.refreshCookie().secure()).isFalse();
        assertThat(identityProperties.refreshCookie().sameSite()).isEqualTo("Strict");
        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-xsrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(header().exists("Set-Cookie"));
        mockMvc.perform(post("/api/v1/auth/login"))
                .andExpect(status().isForbidden());
    }
}
