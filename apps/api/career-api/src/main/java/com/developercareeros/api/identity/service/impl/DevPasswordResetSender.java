package com.developercareeros.api.identity.service.impl;

import com.developercareeros.api.identity.service.PasswordResetSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev & !prod")
public class DevPasswordResetSender implements PasswordResetSender {

    private static final Logger logger = LoggerFactory.getLogger(DevPasswordResetSender.class);

    @Override
    public void sendPasswordResetEmail(String email, String rawToken) {
        logger.warn(
                "Development-only email delivery: no email was sent. Password-reset token for {}: {}",
                email,
                rawToken
        );
    }
}
