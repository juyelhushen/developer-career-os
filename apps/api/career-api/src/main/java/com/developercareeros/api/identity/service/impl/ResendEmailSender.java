package com.developercareeros.api.identity.service.impl;

import com.developercareeros.api.identity.config.IdentityProperties;
import com.developercareeros.api.identity.config.ResendProperties;
import com.developercareeros.api.identity.service.EmailVerificationSender;
import com.developercareeros.api.identity.service.PasswordResetSender;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URLEncoder;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Set;

public final class ResendEmailSender implements EmailVerificationSender, PasswordResetSender {
    private static final int MAX_RESPONSE_BYTES = 16 * 1024;
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();
    private static final Set<String> PROVIDER_ERROR_CODES = Set.of(
            "validation_error", "missing_api_key", "restricted_api_key", "suspended_api_key",
            "invalid_permission", "invalid_idempotency_key", "not_found", "method_not_allowed",
            "concurrent_idempotent_requests", "invalid_idempotent_request", "invalid_attachment",
            "invalid_parameter", "missing_required_field", "missing_required_parameter",
            "daily_quota_exceeded", "monthly_quota_exceeded", "rate_limit_exceeded",
            "application_error", "service_unavailable");
    private final ResendProperties properties;
    private final IdentityProperties identityProperties;
    private final RestClient client;

    public ResendEmailSender(ResendProperties properties, IdentityProperties identityProperties, RestClient client) {
        this.properties = properties;
        this.identityProperties = identityProperties;
        this.client = client;
    }

    @Override
    public void sendVerificationEmail(String email, String rawToken) {
        send(email, rawToken, "/verify-email", "Verify your NextRole email",
                "Verify your email address",
                "You received this email because a NextRole account registration used your email address.",
                "Verify email", identityProperties.emailVerificationTtl(),
                "If you did not request this, you can safely ignore this email.");
    }

    @Override
    public void sendPasswordResetEmail(String email, String rawToken) {
        send(email, rawToken, "/reset-password", "Reset your NextRole password",
                "Reset your password",
                "We received a request to reset the password for your NextRole account.",
                "Reset password", identityProperties.passwordResetTtl(),
                "If you did not request this, ignore this email. Your password will not change.");
    }

    private void send(String recipient, String token, String path, String subject, String heading,
                      String description, String action, Duration ttl, String guidance) {
        String base = properties.frontendBaseUrl().replaceAll("/+$", "");
        String link = base + path + "?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
        String html = """
                <!doctype html>
                <html><body style="font-family:Arial,sans-serif;background:#f4f5fb;color:#171b2c;padding:32px">
                <main style="max-width:560px;margin:auto;background:#ffffff;border-radius:12px;padding:32px">
                <p style="font-weight:bold;color:#5143bd">NextRole</p>
                <h1>%s</h1><p>%s</p>
                <p><a href="%s" style="display:inline-block;background:#5143bd;color:#ffffff;padding:12px 20px;text-decoration:none;border-radius:6px">%s</a></p>
                <p>This link expires in %s.</p><p>%s</p>
                </main></body></html>
                """.formatted(heading, description, HtmlUtils.htmlEscape(link), action, durationText(ttl), guidance);
        EmailRequest request = new EmailRequest(properties.fromEmail(), List.of(recipient), subject, html);
        try {
            client.post().uri("/emails")
                    .headers(headers -> headers.setBearerAuth(properties.apiKey()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .exchange((requestInfo, responseInfo) -> {
                        validateResponse(responseInfo);
                        return null;
                    });
        } catch (ResourceAccessException exception) {
            throw new EmailDeliveryException(isTimeout(exception) ? FailureCategory.TIMEOUT : FailureCategory.NETWORK_FAILURE, null);
        } catch (RestClientException exception) {
            throw new EmailDeliveryException();
        }
    }

    private static void validateResponse(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        MediaType contentType = response.getHeaders().getContentType();
        boolean json = contentType != null && MediaType.APPLICATION_JSON.isCompatibleWith(contentType);
        if (!json) {
            throw new EmailDeliveryException(response.getStatusCode().is2xxSuccessful()
                    ? FailureCategory.INVALID_PROVIDER_RESPONSE : FailureCategory.UNKNOWN_FAILURE, status);
        }

        byte[] body;
        try {
            body = response.getBody().readNBytes(MAX_RESPONSE_BYTES + 1);
        } catch (IOException exception) {
            throw new EmailDeliveryException(isTimeout(exception) ? FailureCategory.TIMEOUT : FailureCategory.NETWORK_FAILURE, status);
        }
        JsonNode jsonBody;
        try {
            jsonBody = body.length <= MAX_RESPONSE_BYTES ? JSON.readTree(body) : null;
        } catch (JacksonException exception) {
            jsonBody = null;
        }
        if (!response.getStatusCode().is2xxSuccessful()) {
            JsonNode name = jsonBody == null ? null : jsonBody.get("name");
            FailureCategory category = name != null && name.isTextual() && PROVIDER_ERROR_CODES.contains(name.asText())
                    ? FailureCategory.PROVIDER_REJECTED : FailureCategory.UNKNOWN_FAILURE;
            throw new EmailDeliveryException(category, status);
        }
        JsonNode id = jsonBody == null ? null : jsonBody.get("id");
        if (id == null || !id.isTextual() || id.asText().isBlank()) {
            throw new EmailDeliveryException(FailureCategory.INVALID_PROVIDER_RESPONSE, status);
        }
    }

    private static boolean isTimeout(Throwable exception) {
        Throwable current = exception;
        for (int depth = 0; current != null && depth < 20; depth++, current = current.getCause()) {
            if (current instanceof HttpTimeoutException || current instanceof SocketTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private static String durationText(Duration ttl) {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalStateException("Email token expiry must be positive.");
        }
        if (ttl.toSeconds() % 3600 == 0) return ttl.toHours() + " hours";
        if (ttl.toSeconds() % 60 == 0) return ttl.toMinutes() + " minutes";
        return ttl.toSeconds() + " seconds";
    }

    private record EmailRequest(String from, List<String> to, String subject, String html) {
    }

    public enum FailureCategory {
        PROVIDER_REJECTED, NETWORK_FAILURE, TIMEOUT, INVALID_PROVIDER_RESPONSE, UNKNOWN_FAILURE
    }

    public static final class EmailDeliveryException extends RuntimeException {
        private final FailureCategory category;
        private final Integer httpStatus;

        public EmailDeliveryException() {
            this(FailureCategory.UNKNOWN_FAILURE, null);
        }

        public EmailDeliveryException(FailureCategory category, Integer httpStatus) {
            super("Transactional email delivery failed.");
            this.category = java.util.Objects.requireNonNull(category);
            this.httpStatus = httpStatus;
        }

        public FailureCategory category() {
            return category;
        }

        public Integer httpStatus() {
            return httpStatus;
        }
    }
}
