package com.developercareeros.api.identity.dto.response;

import java.time.Instant;
import java.util.UUID;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Instant expiresAt,
        UUID sessionId
) {
}
