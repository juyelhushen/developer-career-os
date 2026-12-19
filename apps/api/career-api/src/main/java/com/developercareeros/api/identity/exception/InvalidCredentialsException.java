package com.developercareeros.api.identity.exception;

import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends IdentityException {

    public static final String MESSAGE = "Email or password is incorrect.";

    public InvalidCredentialsException() {
        super("AUTHENTICATION_FAILED", MESSAGE, HttpStatus.UNAUTHORIZED);
    }
}
