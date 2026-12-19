package com.developercareeros.api.identity.service.impl;

import com.developercareeros.api.identity.config.IdentityProperties;
import com.developercareeros.api.identity.service.RequestThrottle;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single-process throttling implementation; multi-instance deployments should provide a shared RequestThrottle.
 */
@Component
public class InMemoryRequestThrottle implements RequestThrottle {

    private static final int MAX_TRACKED_KEYS = 10_000;

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final IdentityProperties properties;
    private final Clock clock;

    public InMemoryRequestThrottle(IdentityProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public boolean allow(String key) {
        Instant now = clock.instant();
        IdentityProperties.Throttle throttle = properties.throttle();

        if (windows.size() >= MAX_TRACKED_KEYS && !windows.containsKey(key)) {
            windows.entrySet().removeIf(entry ->
                    !entry.getValue().startedAt().plus(throttle.window()).isAfter(now));
            if (windows.size() >= MAX_TRACKED_KEYS) {
                return false;
            }
        }

        Window updated = windows.compute(key, (ignored, current) -> {
            if (current == null || !current.startedAt().plus(throttle.window()).isAfter(now)) {
                return new Window(now, 1);
            }
            return new Window(current.startedAt(), current.count() + 1);
        });
        return updated.count() <= throttle.maxAttempts();
    }

    private record Window(Instant startedAt, int count) {
    }
}
