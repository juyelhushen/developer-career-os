package com.developercareeros.api.identity.exception;

import org.springframework.http.HttpStatus;

public class InvalidIdentityTokenException extends IdentityException {

    public InvalidIdentityTokenException() {
        super("INVALID_TOKEN", "The token is invalid or has expired.", HttpStatus.BAD_REQUEST);
    }
}
