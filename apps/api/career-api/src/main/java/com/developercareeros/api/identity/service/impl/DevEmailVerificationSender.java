package com.developercareeros.api.identity.service.impl;

import com.developercareeros.api.identity.service.EmailVerificationSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev & !prod")
public class DevEmailVerificationSender implements EmailVerificationSender {

    private static final Logger logger = LoggerFactory.getLogger(DevEmailVerificationSender.class);

    @Override
    public void sendVerificationEmail(String email, String rawToken) {
        logger.warn(
                "Development-only email delivery: no email was sent. Verification token for {}: {}",
                email,
                rawToken
        );
    }
}
