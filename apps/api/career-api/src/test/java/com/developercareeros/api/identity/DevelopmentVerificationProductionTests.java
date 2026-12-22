package com.developercareeros.api.identity;

import com.developercareeros.api.identity.service.impl.DevelopmentVerificationSender;
import com.developercareeros.api.identity.service.impl.ResendEmailSender;
import com.developercareeros.api.identity.service.EmailVerificationSender;
import com.developercareeros.api.identity.service.PasswordResetSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles({"dev", "prod"})
@SpringBootTest(properties = {
        "app.resume.storage.enabled=false",
        "app.identity.email.api-key=test-key",
        "app.identity.email.from-email=sender@example.test",
        "app.identity.email.frontend-base-url=https://app.example.test"
})
@AutoConfigureMockMvc
class DevelopmentVerificationProductionTests {
    @Autowired private MockMvc mvc;
    @Autowired private ApplicationContext context;

    @Test
    void productionDoesNotEnableDevelopmentLoggingOrTokenEndpoint() throws Exception {
        assertThat(context.getBeansOfType(DevelopmentVerificationSender.class)).isEmpty();
        assertThat(context.getBean(EmailVerificationSender.class)).isInstanceOf(ResendEmailSender.class)
                .isSameAs(context.getBean(PasswordResetSender.class));
        mvc.perform(post("/api/v1/internal/dev/verification-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"recipient@example.test\"}"))
                .andExpect(status().isUnauthorized());
    }
}
