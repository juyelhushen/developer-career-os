package com.developercareeros.api.identity.service;

public interface PasswordResetSender {

    void sendPasswordResetEmail(String email, String rawToken);
}
