package com.developercareeros.api.identity.exception;

import org.springframework.http.HttpStatus;

public class RefreshTokenReuseException extends IdentityException {

    public RefreshTokenReuseException() {
        super("REFRESH_TOKEN_REUSE", "The refresh session is no longer valid.", HttpStatus.UNAUTHORIZED);
    }
}
