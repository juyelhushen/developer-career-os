package com.developercareeros.api.careerprofile.security;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Fixed local identity for development only; never use this provider for real user isolation.
 */
@Component
@Profile("dev")
public class DevCurrentUserProvider implements CurrentUserProvider {

    private static final UUID DEVELOPMENT_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Override
    public UUID getCurrentUserId() {
        return DEVELOPMENT_USER_ID;
    }
}
