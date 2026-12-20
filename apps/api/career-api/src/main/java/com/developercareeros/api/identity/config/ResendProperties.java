package com.developercareeros.api.identity.config;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

@Validated
@ConfigurationProperties(prefix = "app.identity.email")
public record ResendProperties(
        @NotBlank String apiKey,
        @NotBlank @Email String fromEmail,
        @NotBlank String frontendBaseUrl
) {
    public ResendProperties {
        if (frontendBaseUrl != null && !frontendBaseUrl.isBlank()) {
            try {
                URI uri = URI.create(frontendBaseUrl);
                boolean https = "https".equalsIgnoreCase(uri.getScheme());
                boolean localHttp = "http".equalsIgnoreCase(uri.getScheme())
                        && "localhost".equalsIgnoreCase(uri.getHost());
                if ((!https && !localHttp) || uri.getHost() == null
                        || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Email frontend base URL must be an absolute HTTPS URL, or localhost HTTP in development, without credentials, query, or fragment.");
            }
        }
    }

    @Override
    public String toString() {
        return "ResendProperties[redacted]";
    }
}
