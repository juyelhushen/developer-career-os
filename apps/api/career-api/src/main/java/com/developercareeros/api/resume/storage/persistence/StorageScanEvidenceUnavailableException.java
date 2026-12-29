package com.developercareeros.api.resume.storage.persistence;

public class StorageScanEvidenceUnavailableException extends RuntimeException {
    public StorageScanEvidenceUnavailableException(String message) {
        super(message);
    }

    public StorageScanEvidenceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
