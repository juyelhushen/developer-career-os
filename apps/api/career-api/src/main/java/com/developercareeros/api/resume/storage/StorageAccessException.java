package com.developercareeros.api.resume.storage;

public class StorageAccessException extends RuntimeException {
    public StorageAccessException(String message, Throwable cause) {
        super(message, cause);
    }

    public StorageAccessException(String message) {
        super(message);
    }
}

