package com.developercareeros.api.security;

import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.identity.IdentityTestConfiguration.TestIdentityEmailSender;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest(properties = "app.identity.max-failed-login-attempts=4")
@AutoConfigureMockMvc
@Import(IdentityTestConfiguration.class)
class CsrfCookieIntegrationTests {

    private static final String PASSWORD = "StrongPassword@123";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestIdentityEmailSender emailSender;

    @BeforeEach
    void seedUserRole() {
        jdbcTemplate.update(
                "merge into identity_roles (role_code, description, created_at) key(role_code) values (?, ?, ?)",
                "USER", "Standard Career OS user", Instant.now()
        );
    }

    @Test
    void csrfEndpointIssuesCookieAndPlainHeaderAllowsLoginRefreshAndLogout() throws Exception {
        String email = registerAndVerify();
        CsrfTokens csrf = csrfTokens();
        assertThat(csrf.maskedToken()).isNotBlank().isNotEqualTo(csrf.cookie().getValue());

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.cookie().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email)))
                .andExpect(status().isOk())
                .andReturn();

        Cookie refreshCookie = responseCookie(login, "NEXTROLE_REFRESH");
        MvcResult refresh = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(csrf.cookie(), refreshCookie)
                        .header("X-XSRF-TOKEN", csrf.cookie().getValue()))
                .andExpect(status().isOk())
                .andReturn();

        Cookie rotatedRefreshCookie = responseCookie(refresh, "NEXTROLE_REFRESH");
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(csrf.cookie(), rotatedRefreshCookie)
                        .header("X-XSRF-TOKEN", csrf.cookie().getValue()))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(csrf.cookie(), rotatedRefreshCookie)
                        .header("X-XSRF-TOKEN", csrf.cookie().getValue()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingAndInvalidCookieOrHeaderAreRejected() throws Exception {
        CsrfTokens csrf = csrfTokens();
        for (String endpoint : new String[]{"login", "refresh", "logout"}) {
            mockMvc.perform(post("/api/v1/auth/" + endpoint)
                            .cookie(csrf.cookie())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody("nobody@example.test")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/v1/auth/" + endpoint)
                            .cookie(csrf.cookie())
                            .header("X-XSRF-TOKEN", "invalid-token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody("nobody@example.test")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/v1/auth/" + endpoint)
                            .header("X-XSRF-TOKEN", csrf.cookie().getValue())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody("nobody@example.test")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/v1/auth/" + endpoint)
                            .cookie(new Cookie("XSRF-TOKEN", "different-token"))
                            .header("X-XSRF-TOKEN", csrf.cookie().getValue())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody("nobody@example.test")))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void maskedRequestAttributeIsAcceptedAsFormParameterButPlainParameterIsRejected() throws Exception {
        CsrfTokens csrf = csrfTokens();
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(csrf.cookie())
                        .param("_csrf", csrf.maskedToken()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(csrf.cookie())
                        .param("_csrf", csrf.cookie().getValue()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.maskedToken()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", "invalid-token")
                        .param("_csrf", csrf.maskedToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    void requestAttributesAreRemaskedForTheSameCookie() throws Exception {
        CsrfTokens csrf = csrfTokens();
        MvcResult result = mockMvc.perform(get("/api/v1/auth/csrf").cookie(csrf.cookie()))
                .andExpect(status().isOk())
                .andReturn();
        String secondMaskedToken = JsonPath.read(result.getResponse().getContentAsString(), "$.data");
        assertThat(secondMaskedToken).isNotBlank().isNotEqualTo(csrf.maskedToken());
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(csrf.cookie())
                        .param("_csrf", secondMaskedToken))
                .andExpect(status().isNoContent());
    }

    private CsrfTokens csrfTokens() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        String maskedToken = JsonPath.read(result.getResponse().getContentAsString(), "$.data");
        return new CsrfTokens(responseCookie(result, "XSRF-TOKEN"), maskedToken);
    }

    private String registerAndVerify() throws Exception {
        String email = "csrf-" + UUID.randomUUID() + "@example.test";
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email)))
                .andExpect(status().isAccepted());
        String token = emailSender.verificationTokenFor(email);
        assertThat(token).isNotBlank();
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(token)))
                .andExpect(status().isOk());
        return email;
    }

    private static Cookie responseCookie(MvcResult result, String name) {
        String prefix = name + "=";
        String value = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(header -> header.startsWith(prefix))
                .map(header -> header.substring(prefix.length()).split(";", 2)[0])
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing response cookie: " + name));
        assertThat(value).isNotBlank();
        return new Cookie(name, value);
    }

    private static String loginBody(String email) {
        return """
                {"email":"%s","password":"%s"}
                """.formatted(email, PASSWORD);
    }

    private record CsrfTokens(Cookie cookie, String maskedToken) {
    }
}
