package com.developercareeros.api.identity.service;

public interface EmailVerificationSender {

    void sendVerificationEmail(String email, String rawToken);

}
