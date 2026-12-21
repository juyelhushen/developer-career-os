package com.developercareeros.api.resume.storage;

public record StoredObjectMetadata(StoredObjectId id, long sizeBytes, String sha256, DocumentFormat format) {
    @Override
    public String toString() { return "StoredObjectMetadata[redacted]"; }
}
