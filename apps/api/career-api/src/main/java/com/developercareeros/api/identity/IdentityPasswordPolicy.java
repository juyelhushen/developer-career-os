package com.developercareeros.api.identity;

import com.developercareeros.api.identity.exception.InvalidPasswordException;

import java.nio.charset.StandardCharsets;

public final class IdentityPasswordPolicy {

    private IdentityPasswordPolicy() {
    }

    public static void validate(String password) {
        byte[] bytes = password.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 12 || bytes.length > 72
                || !password.matches("^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])(?=.*[^A-Za-z0-9]).+$")) {
            throw new InvalidPasswordException();
        }
    }
}
