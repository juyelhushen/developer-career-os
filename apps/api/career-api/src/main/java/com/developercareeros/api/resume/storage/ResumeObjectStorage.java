package com.developercareeros.api.resume.storage;

import java.io.InputStream;
import java.util.UUID;

public interface ResumeObjectStorage {
    /**
     * Consumes and closes input, including on failure. operationId must be random and stable for a retry.
     * A duplicate operation fails rather than overwriting; callers can reconcile using findQuarantine.
     * expectedSha256 is optional and is never treated as proof of document safety.
     * On an unavailable provider the outcome can be uncertain; reconcile before retrying.
     */
    StoredObjectMetadata writeQuarantine(UUID operationId, DocumentFormat format, InputStream input, String expectedSha256);

    /** Reconcile an operation by its generated key and return the provider-assigned exact version. */
    StoredObjectMetadata findQuarantine(UUID operationId);

    StoredObjectMetadata findVerified(UUID operationId);

    /** Caller must close the returned stream. Reads are pinned to this exact version. */
    InputStream read(StoredObjectId object);

    StoredObjectMetadata metadata(StoredObjectId object);

    /** Promotes an exact source to a unique destination; the caller must authorize and verify a clean scan first. */
    StoredObjectMetadata promote(StoredObjectId source, UUID operationId);

    /** Only quarantine versions may be deleted by this operation. */
    void deleteTemporary(StoredObjectId object);
}
