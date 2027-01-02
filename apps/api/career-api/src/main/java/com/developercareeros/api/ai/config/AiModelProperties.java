package com.developercareeros.api.ai.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

@Validated
@ConfigurationProperties(prefix = "app.ai")
public record AiModelProperties(
        @NotNull Provider provider,
        @NotBlank String model,
        @NotBlank String baseUrl,
        @Valid @NotNull Generation generation,
        String deploymentId,
        String resolvedModelDigest
) {

    public AiModelProperties {
        provider = provider == null ? Provider.OLLAMA : provider;
        model = model == null ? "llama3.2" : model;
        baseUrl = baseUrl == null ? "http://localhost:11434" : baseUrl;
        generation = generation == null ? new Generation(null, null) : generation;
        deploymentId = normalizeOptional(deploymentId);
        resolvedModelDigest = normalizeOptional(resolvedModelDigest);

        validateBaseUrl(baseUrl);
    }

    public AiModelIdentity identity() {
        return new AiModelIdentity(provider, model, URI.create(baseUrl), deploymentId, resolvedModelDigest);
    }

    private static String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static void validateBaseUrl(String value) {
        try {
            URI uri = URI.create(value);
            if (!uri.isAbsolute()
                    || !("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getQuery() != null
                    || uri.getFragment() != null) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "AI base URL must be an absolute HTTP(S) URL without credentials, query, or fragment."
            );
        }
    }

    public enum Provider {
        OLLAMA
    }

    public record Generation(
            @NotNull
            @DecimalMin("0.0")
            @DecimalMax("2.0")
            Double temperature,
            @PositiveOrZero Integer seed
    ) {
        public Generation {
            temperature = temperature == null ? 0.0 : temperature;
        }
    }
}
