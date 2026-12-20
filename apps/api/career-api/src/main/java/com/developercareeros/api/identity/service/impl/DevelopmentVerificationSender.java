package com.developercareeros.api.identity.service.impl;

import com.developercareeros.api.identity.service.EmailVerificationSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev & !prod & !resend & !test")
public class DevelopmentVerificationSender implements EmailVerificationSender {
    private static final Logger logger = LoggerFactory.getLogger(DevelopmentVerificationSender.class);

    @Override
    public void sendVerificationEmail(String email, String rawToken) {
        logger.warn("Development-only verification token for {}: {}", email, rawToken);
    }
}
