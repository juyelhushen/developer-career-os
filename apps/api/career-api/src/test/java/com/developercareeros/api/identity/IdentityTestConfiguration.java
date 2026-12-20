package com.developercareeros.api.identity;

import com.developercareeros.api.identity.service.EmailVerificationSender;
import com.developercareeros.api.identity.service.PasswordResetSender;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@TestConfiguration(proxyBeanMethods = false)
@Profile({"test", "postgres-it"})
public class IdentityTestConfiguration {

    @Bean
    TestIdentityEmailSender testIdentityEmailSender() {
        return new TestIdentityEmailSender();
    }

    public static class TestIdentityEmailSender implements EmailVerificationSender, PasswordResetSender {

        private final ConcurrentMap<String, String> verificationTokens = new ConcurrentHashMap<>();
        private final ConcurrentMap<String, String> resetTokens = new ConcurrentHashMap<>();

        @Override
        public void sendVerificationEmail(String email, String rawToken) {
            verificationTokens.put(email, rawToken);
        }

        @Override
        public void sendPasswordResetEmail(String email, String rawToken) {
            resetTokens.put(email, rawToken);
        }

        public String verificationTokenFor(String email) {
            return verificationTokens.get(email);
        }

        public String resetTokenFor(String email) {
            return resetTokens.get(email);
        }

        public void clear() {
            verificationTokens.clear();
            resetTokens.clear();
        }
    }
}
