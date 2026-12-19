package com.developercareeros.api.identity.exception;

import org.springframework.http.HttpStatus;

public class InvalidPasswordException extends IdentityException {

    public InvalidPasswordException() {
        super(
                "INVALID_PASSWORD",
                "Password must be 12 to 72 UTF-8 bytes and include lowercase, uppercase, numeric and special characters.",
                HttpStatus.BAD_REQUEST
        );
    }
}
