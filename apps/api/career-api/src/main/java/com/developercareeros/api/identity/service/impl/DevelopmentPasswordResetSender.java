package com.developercareeros.api.identity.service.impl;

import com.developercareeros.api.identity.service.PasswordResetSender;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev & !prod & !resend & !test")
public class DevelopmentPasswordResetSender implements PasswordResetSender {
    @Override
    public void sendPasswordResetEmail(String email, String rawToken) {
        throw new PasswordResetDeliveryUnavailableException();
    }

    public static final class PasswordResetDeliveryUnavailableException extends RuntimeException {
        public PasswordResetDeliveryUnavailableException() {
            super("Password-reset email delivery is unavailable in this development profile.");
        }
    }
}
