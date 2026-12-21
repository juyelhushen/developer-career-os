package com.developercareeros.api.resume.storage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import static com.developercareeros.api.resume.storage.StorageException.Code.*;

final class InMemoryResumeObjectStorage implements ResumeObjectStorage {
    private static final String BUCKET = "local-memory";
    private static final long MAX_RETAINED_BYTES = 32L * 1024 * 1024;
    private static final int MAX_IDENTITIES = 4096;
    private final StorageProperties properties;
    private final Map<StoredObjectId, Entry> objects = new HashMap<>();
    private final Set<StoredObjectId> used = new HashSet<>();
    private long retainedBytes;

    private record Entry(byte[] bytes, StoredObjectMetadata metadata) {}

    InMemoryResumeObjectStorage(StorageProperties properties) {
        this.properties = properties;
    }

    @Override
    public synchronized StoredObjectMetadata writeQuarantine(UUID operationId, DocumentFormat format,
                                                              InputStream input, String expectedSha256) {
        if (input == null) throw failure(INCOMPLETE_TRANSFER, "A document stream is required.");
        StoredObjectId id;
        StoredObjectMetadata result;
        byte[] bytes;
        try (input) {
            id = identity(properties.quarantinePrefix(), operationId);
            if (used.contains(id)) throw failure(OBJECT_ALREADY_EXISTS, "Storage operation already exists.");
            if (used.size() >= MAX_IDENTITIES) throw failure(STORAGE_UNAVAILABLE, "Local storage capacity exceeded.");
            if (format == null || !properties.allowedFormats().contains(format)) {
                throw failure(UNSUPPORTED_FORMAT, "Unsupported document format.");
            }
            if (expectedSha256 != null && !expectedSha256.matches("[0-9a-f]{64}")) {
                throw failure(CHECKSUM_MISMATCH, "Document checksum does not match.");
            }
            MessageDigest digest = sha256();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            long count = 0;
            while (true) {
                int read = input.read(chunk, 0, (int) Math.min(chunk.length, properties.maxFileSize() - count + 1));
                if (read < 0) break;
                if (read == 0) throw failure(INCOMPLETE_TRANSFER, "Document stream did not make progress.");
                count += read;
                if (count > properties.maxFileSize()) throw failure(OBJECT_TOO_LARGE, "Document exceeds the size limit.");
                if (retainedBytes + count > MAX_RETAINED_BYTES) throw failure(STORAGE_UNAVAILABLE, "Local storage capacity exceeded.");
                digest.update(chunk, 0, read);
                buffer.write(chunk, 0, read);
            }
            if (count == 0) throw failure(INCOMPLETE_TRANSFER, "Empty document is not supported.");
            String checksum = HexFormat.of().formatHex(digest.digest());
            if (expectedSha256 != null && !expectedSha256.equals(checksum)) {
                throw failure(CHECKSUM_MISMATCH, "Document checksum does not match.");
            }
            bytes = buffer.toByteArray();
            result = new StoredObjectMetadata(id, count, checksum, format);
        } catch (IOException ex) {
            throw failure(INCOMPLETE_TRANSFER, "Document transfer could not be completed.");
        }
        objects.put(id, new Entry(bytes, result));
        used.add(id);
        retainedBytes += result.sizeBytes();
        return result;
    }

    @Override
    public synchronized StoredObjectMetadata findQuarantine(UUID operationId) {
        return metadata(identity(properties.quarantinePrefix(), operationId));
    }

    @Override
    public synchronized StoredObjectMetadata findVerified(UUID operationId) {
        return metadata(identity(properties.verifiedPrefix(), operationId));
    }

    @Override
    public synchronized InputStream read(StoredObjectId object) {
        return new ByteArrayInputStream(require(object).bytes());
    }

    @Override
    public synchronized StoredObjectMetadata metadata(StoredObjectId object) {
        return require(object).metadata();
    }

    @Override
    public synchronized StoredObjectMetadata promote(StoredObjectId source, UUID operationId) {
        if (!isIdentity(source, properties.quarantinePrefix())) throw failure(INVALID_OBJECT_IDENTITY, "Invalid source object.");
        Entry entry = require(source);
        StoredObjectId destination = identity(properties.verifiedPrefix(), operationId);
        if (used.contains(destination)) throw failure(OBJECT_ALREADY_EXISTS, "Storage operation already exists.");
        if (used.size() >= MAX_IDENTITIES || retainedBytes + entry.bytes().length > MAX_RETAINED_BYTES) {
            throw failure(STORAGE_UNAVAILABLE, "Local storage capacity exceeded.");
        }
        var metadata = new StoredObjectMetadata(destination, entry.metadata().sizeBytes(),
                entry.metadata().sha256(), entry.metadata().format());
        objects.put(destination, new Entry(entry.bytes(), metadata));
        used.add(destination);
        retainedBytes += entry.bytes().length;
        return metadata;
    }

    @Override
    public synchronized void deleteTemporary(StoredObjectId object) {
        if (!isIdentity(object, properties.quarantinePrefix())) throw failure(INVALID_OBJECT_IDENTITY, "Invalid temporary object.");
        Entry entry = objects.remove(object);
        if (entry == null) throw failure(OBJECT_NOT_FOUND, "Storage object not found.");
        retainedBytes -= entry.bytes().length;
    }

    private Entry require(StoredObjectId object) {
        if (!isIdentity(object, properties.quarantinePrefix()) && !isIdentity(object, properties.verifiedPrefix())) {
            throw failure(INVALID_OBJECT_IDENTITY, "Invalid storage object identity.");
        }
        Entry entry = objects.get(object);
        if (entry == null) throw failure(OBJECT_NOT_FOUND, "Storage object not found.");
        return entry;
    }

    private StoredObjectId identity(String prefix, UUID operationId) {
        if (operationId == null || operationId.version() != 4 || operationId.variant() != 2) {
            throw failure(INVALID_OBJECT_IDENTITY, "A random operation ID is required.");
        }
        return new StoredObjectId(BUCKET, prefix + operationId, operationId.toString());
    }

    private boolean isIdentity(StoredObjectId object, String prefix) {
        if (object == null || !BUCKET.equals(object.bucket()) || !object.key().startsWith(prefix)) return false;
        try {
            UUID id = UUID.fromString(object.versionId());
            return id.version() == 4 && id.variant() == 2 && object.key().equals(prefix + id)
                    && object.versionId().equals(id.toString());
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }

    private static StorageException failure(StorageException.Code code, String message) {
        return new StorageException(code, message);
    }
}
