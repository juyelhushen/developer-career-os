package com.developercareeros.api.ai;

import com.developercareeros.api.ai.config.AiModelProperties;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.fail;

public final class OllamaIntegrationTestSupport {

    private OllamaIntegrationTestSupport() {
    }

    public static void requireAvailable(AiModelProperties properties) {
        URI endpoint = URI.create(properties.baseUrl().replaceAll("/+$", "") + "/api/tags");
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        try {
            HttpResponse<Void> response = client.send(
                    request,
                    HttpResponse.BodyHandlers.discarding()
            );
            if (response.statusCode() != 200) {
                failDiagnostic(properties, AiFailureCategory.PROVIDER_ERROR);
            }
        } catch (HttpTimeoutException exception) {
            failDiagnostic(properties, AiFailureCategory.PROVIDER_TIMEOUT);
        } catch (IOException exception) {
            failDiagnostic(properties, AiFailureCategory.PROVIDER_UNAVAILABLE);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            failDiagnostic(properties, AiFailureCategory.WORKFLOW_ERROR);
        }
    }

    private static void failDiagnostic(
            AiModelProperties properties,
            AiFailureCategory category
    ) {
        AiFailure failure = AiFailure.create(category, "preflight");
        fail("Ollama integration preflight failed: provider="
                + properties.provider()
                + ", model=" + safeModelTag(properties.model())
                + ", stage=" + failure.stageName()
                + ", category=" + failure.category()
                + ", errorCode=" + failure.errorCode());
    }

    private static String safeModelTag(String model) {
        if (!StringUtils.hasText(model)) {
            return "unknown";
        }
        StringBuilder safe = new StringBuilder();
        model.codePoints()
                .filter(codePoint -> !Character.isISOControl(codePoint))
                .limit(64)
                .forEach(safe::appendCodePoint);
        return safe.isEmpty() ? "unknown" : safe.toString();
    }
}
