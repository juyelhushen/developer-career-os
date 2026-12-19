package com.developercareeros.api.identity.service;

import com.developercareeros.api.identity.dto.response.LoginResponse;

import java.time.Instant;

public record IssuedSession(
        LoginResponse response,
        String rawRefreshToken,
        Instant refreshTokenExpiresAt
) {
}
