package com.developercareeros.api.identity;

import java.util.Locale;

public final class IdentityEmailNormalizer {

    private IdentityEmailNormalizer() {
    }

    public static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
