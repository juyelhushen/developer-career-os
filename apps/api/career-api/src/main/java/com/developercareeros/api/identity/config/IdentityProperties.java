package com.developercareeros.api.identity.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.identity")
public record IdentityProperties(
        Duration emailVerificationTtl,
        Duration passwordResetTtl,
        Duration refreshTokenTtl,
        int maxFailedLoginAttempts,
        Duration loginLockoutDuration,
        Throttle throttle,
        RefreshCookie refreshCookie
) {
    public record Throttle(int maxAttempts, Duration window) {
    }

    public record RefreshCookie(String name, boolean secure, String sameSite, String path) {
    }
}
