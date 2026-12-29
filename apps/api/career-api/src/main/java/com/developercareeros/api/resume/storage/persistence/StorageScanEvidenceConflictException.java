package com.developercareeros.api.resume.storage.persistence;

public class StorageScanEvidenceConflictException extends RuntimeException {
    public StorageScanEvidenceConflictException(Throwable cause) {
        super("Scan evidence conflicts with the current attempt.", cause);
    }
}
