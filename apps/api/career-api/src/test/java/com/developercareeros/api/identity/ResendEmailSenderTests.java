package com.developercareeros.api.identity;

import com.developercareeros.api.identity.config.IdentityProperties;
import com.developercareeros.api.identity.config.ResendProperties;
import com.developercareeros.api.identity.service.impl.ResendEmailSender;
import com.developercareeros.api.identity.service.impl.ResendEmailSender.EmailDeliveryException;
import com.developercareeros.api.identity.service.impl.ResendEmailSender.FailureCategory;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ResendEmailSenderTests {
    private MockRestServiceServer server;
    private ResendEmailSender sender;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.resend.com");
        server = MockRestServiceServer.bindTo(builder).build();
        IdentityProperties identity = new IdentityProperties(
                Duration.ofHours(24), Duration.ofMinutes(30), Duration.ofDays(30),
                5, Duration.ofMinutes(15), null, null);
        sender = new ResendEmailSender(
                new ResendProperties("test-key", "sender@example.test", "https://app.example.test"),
                identity, builder.build());
    }

    @Test
    void sendsVerificationEmailWithCorrectRequestAndExpiry() {
        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.from").value("sender@example.test"))
                .andExpect(jsonPath("$.to[0]").value("recipient@example.test"))
                .andExpect(jsonPath("$.subject").value("Verify your NextRole email"))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("NextRole"),
                        org.hamcrest.Matchers.containsString("https://app.example.test/verify-email?token=example-token"),
                        org.hamcrest.Matchers.containsString("24 hours"),
                        org.hamcrest.Matchers.containsString("ignore"))))
                .andRespond(withSuccess("{\"id\":\"accepted-id\"}", MediaType.APPLICATION_JSON));
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        root.addAppender(logs);
        try {
            sender.sendVerificationEmail("recipient@example.test", "example-token");
            server.verify();
            assertThat(logs.list).allSatisfy(event ->
                    assertThat(event.getFormattedMessage()).doesNotContain("example-token"));
        } finally {
            root.detachAppender(logs);
            logs.stop();
        }
    }

    @Test
    void sendsPasswordResetEmailWithEncodedLinkAndConfiguredExpiry() {
        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(jsonPath("$.subject").value("Reset your NextRole password"))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("https://app.example.test/reset-password?token=example%26token"),
                        org.hamcrest.Matchers.containsString("30 minutes"),
                        org.hamcrest.Matchers.containsString("Your password will not change"))))
                .andRespond(withSuccess("{\"id\":\"accepted-id\"}", MediaType.APPLICATION_JSON));
        sender.sendPasswordResetEmail("recipient@example.test", "example&token");
        server.verify();
    }

    @Test
    void rejectsProviderErrorsAndNeverIncludesSensitiveResponseInExceptions() {
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"test-key example-token\"}"));
        assertSanitizedFailure(() -> sender.sendVerificationEmail("recipient@example.test", "example-token"));
        server.verify();
    }

    @Test
    void classifiesKnownProviderRejectionsWithoutRetainingResponseDetails() {
        expectProviderError(HttpStatus.UNAUTHORIZED, "missing_api_key");
        expectProviderError(HttpStatus.FORBIDDEN, "validation_error");
        expectProviderError(HttpStatus.UNPROCESSABLE_ENTITY, "missing_required_field");
        expectProviderError(HttpStatus.INTERNAL_SERVER_ERROR, "application_error");
        for (int status : new int[]{401, 403, 422, 500}) {
            assertFailure(() -> sender.sendVerificationEmail("recipient@example.test", "example-token"),
                    FailureCategory.PROVIDER_REJECTED, status);
        }
        server.verify();
    }

    @Test
    void treatsUnknownMalformedAndOversizedProviderErrorsAsUnknown() {
        expectProviderError(HttpStatus.FORBIDDEN, "unknown-example-token");
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON).body("{invalid"));
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"name\":\"validation_error\",\"message\":\"" + "x".repeat(17000) + "\"}"));
        assertFailure(() -> sender.sendVerificationEmail("recipient@example.test", "example-token"),
                FailureCategory.UNKNOWN_FAILURE, 403);
        for (int i = 0; i < 2; i++) {
            assertFailure(() -> sender.sendVerificationEmail("recipient@example.test", "example-token"),
                    FailureCategory.UNKNOWN_FAILURE, 400);
        }
        server.verify();
    }

    @Test
    void classifiesMalformedAndMissingSuccessResponses() {
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withSuccess("{invalid", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withSuccess("{\"id\":\"accepted-id\"} {}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withSuccess("{\"id\":\" \"}", MediaType.APPLICATION_JSON));
        for (int i = 0; i < 4; i++) {
            assertFailure(() -> sender.sendVerificationEmail("recipient@example.test", "example-token"),
                    FailureCategory.INVALID_PROVIDER_RESPONSE, 200);
        }
        server.verify();
    }

    @Test
    void rejectsRedirectsServerErrorsAndMissingAcceptanceId() {
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withStatus(HttpStatus.FOUND).body("{\"id\":\"unexpected\"}"));
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withServerError());
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertSanitizedFailure(() -> sender.sendVerificationEmail("recipient@example.test", "example-token"));
        assertSanitizedFailure(() -> sender.sendVerificationEmail("recipient@example.test", "example-token"));
        assertSanitizedFailure(() -> sender.sendVerificationEmail("recipient@example.test", "example-token"));
        server.verify();
    }

    @Test
    void sanitizesNetworkFailureAndTimeout() {
        RestClient networkClient = RestClient.builder()
                .requestFactory((uri, method) -> {
                    throw new java.io.IOException("example-token test-key");
                }).build();
        IdentityProperties identity = new IdentityProperties(
                Duration.ofHours(24), Duration.ofMinutes(30), Duration.ofDays(30),
                5, Duration.ofMinutes(15), null, null);
        ResendEmailSender failingSender = new ResendEmailSender(
                new ResendProperties("test-key", "sender@example.test", "https://app.example.test"),
                identity, networkClient);
        assertFailure(() -> failingSender.sendVerificationEmail("recipient@example.test", "example-token"),
                FailureCategory.NETWORK_FAILURE, null);
        RestClient timeoutClient = RestClient.builder().requestInterceptor((request, body, execution) -> {
            throw new ResourceAccessException("example-token test-key", new java.net.http.HttpTimeoutException("timeout"));
        }).build();
        ResendEmailSender timeoutSender = new ResendEmailSender(
                new ResendProperties("test-key", "sender@example.test", "https://app.example.test"),
                identity, timeoutClient);
        assertFailure(() -> timeoutSender.sendPasswordResetEmail("recipient@example.test", "example-token"),
                FailureCategory.TIMEOUT, null);
    }

    private void expectProviderError(HttpStatus status, String code) {
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withStatus(status).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"name\":\"" + code + "\",\"message\":\"test-key example-token recipient@example.test\"}"));
    }

    private static void assertFailure(Runnable action, FailureCategory category, Integer status) {
        assertThatThrownBy(action::run)
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessage("Transactional email delivery failed.")
                .hasNoCause()
                .satisfies(error -> {
                    EmailDeliveryException failure = (EmailDeliveryException) error;
                    assertThat(failure.category()).isEqualTo(category);
                    assertThat(failure.httpStatus()).isEqualTo(status);
                    assertThat(failure.toString()).doesNotContain("test-key", "example-token", "recipient@example.test");
                });
    }

    private static void assertSanitizedFailure(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ResendEmailSender.EmailDeliveryException.class)
                .hasMessage("Transactional email delivery failed.")
                .hasNoCause()
                .satisfies(error -> assertThat(error.toString()).doesNotContain("test-key", "example-token"));
    }
}
