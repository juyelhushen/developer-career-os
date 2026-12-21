package com.developercareeros.api.resume.storage;

import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import static com.developercareeros.api.resume.storage.StorageException.Code.STORAGE_UNAVAILABLE;

final class DisabledResumeObjectStorage implements ResumeObjectStorage {
    private StorageException unavailable() {
        return new StorageException(STORAGE_UNAVAILABLE, "Resume storage is unavailable.");
    }
    @Override
    public StoredObjectMetadata writeQuarantine(UUID operationId, DocumentFormat format, InputStream input, String expectedSha256) {
        try {
            if (input != null) input.close();
        } catch (IOException ex) {
            throw unavailable();
        }
        throw unavailable();
    }
    @Override public StoredObjectMetadata findQuarantine(UUID operationId) { throw unavailable(); }
    @Override public StoredObjectMetadata findVerified(UUID operationId) { throw unavailable(); }
    @Override public InputStream read(StoredObjectId object) { throw unavailable(); }
    @Override public StoredObjectMetadata metadata(StoredObjectId object) { throw unavailable(); }
    @Override public StoredObjectMetadata promote(StoredObjectId source, UUID operationId) { throw unavailable(); }
    @Override public void deleteTemporary(StoredObjectId object) { throw unavailable(); }
}
