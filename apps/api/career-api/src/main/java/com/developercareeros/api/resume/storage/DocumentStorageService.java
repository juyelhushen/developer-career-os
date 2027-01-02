package com.developercareeros.api.resume.storage;

import java.io.InputStream;

public interface DocumentStorageService {
    StoredObject store(byte[] content);
    StoredObject store(InputStream content, long maxBytes);

    byte[] retrieve(String storageKey);
    byte[] retrieveVerified(String storageKey, long expectedSize, String expectedSha256);

    boolean exists(String storageKey);

    void delete(String storageKey);

    record StoredObject(String storageKey, long sizeBytes, String sha256) {
    }
}
