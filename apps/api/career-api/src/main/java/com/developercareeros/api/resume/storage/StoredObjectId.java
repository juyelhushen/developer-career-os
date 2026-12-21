package com.developercareeros.api.resume.storage;

import static com.developercareeros.api.resume.storage.StorageException.Code.INVALID_OBJECT_IDENTITY;

public record StoredObjectId(String bucket, String key, String versionId) {
    public StoredObjectId {
        if (bucket == null || bucket.isBlank() || key == null || key.isBlank()
                || versionId == null || versionId.isBlank()
                || bucket.length() > 255 || key.length() > 1024 || versionId.length() > 1024
                || bucket.chars().anyMatch(Character::isISOControl)
                || key.chars().anyMatch(Character::isISOControl)
                || versionId.chars().anyMatch(Character::isISOControl)) {
            throw new StorageException(INVALID_OBJECT_IDENTITY, "Invalid storage object identity.");
        }
    }

    @Override
    public String toString() { return "StoredObjectId[redacted]"; }
}
