package com.developercareeros.api.identity.exception;

import org.springframework.http.HttpStatus;

public class RateLimitExceededException extends IdentityException {

    public RateLimitExceededException() {
        super("RATE_LIMITED", "Too many requests. Please try again later.", HttpStatus.TOO_MANY_REQUESTS);
    }
}
