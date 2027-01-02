package com.developercareeros.api.ai.config;

import java.net.URI;

public record AiModelIdentity(
        AiModelProperties.Provider provider,
        String configuredModelTag,
        URI baseUrl,
        String deploymentId,
        String resolvedModelDigest
) implements java.io.Serializable {
}
