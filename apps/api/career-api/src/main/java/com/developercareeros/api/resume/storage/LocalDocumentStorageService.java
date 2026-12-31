package com.developercareeros.api.resume.storage;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

@Service

public class LocalDocumentStorageService implements DocumentStorageService {

    private static final String STORAGE_KEY_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final int COLLISION_RETRIES = 128;
    private static final Set<PosixFilePermission> PRIVATE_PERMISSIONS =
            PosixFilePermissions.fromString("rw-------");

    private final Path root;
    private final Supplier<UUID> keySupplier;

    @Autowired
    public LocalDocumentStorageService(StorageProperties properties) {
        this(properties, UUID::randomUUID);
    }

    LocalDocumentStorageService(StorageProperties properties, Supplier<UUID> keySupplier) {
        this.keySupplier = keySupplier == null ? UUID::randomUUID : keySupplier;
        Path configured = properties.root().toAbsolutePath().normalize();
        try {
            if (Files.exists(configured, LinkOption.NOFOLLOW_LINKS) && Files.isSymbolicLink(configured)) {
                throw new StorageAccessException("Document storage root is unsafe.");
            }
            Files.createDirectories(configured);
            if (Files.isSymbolicLink(configured)
                    || !Files.isDirectory(configured, LinkOption.NOFOLLOW_LINKS)) {
                throw new StorageAccessException("Document storage root is unsafe.");
            }
            this.root = configured.toRealPath(LinkOption.NOFOLLOW_LINKS).normalize();
            if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
                throw new StorageAccessException("Document storage root is unsafe.");
            }
        } catch (StorageAccessException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new StorageAccessException("Document storage is unavailable.", exception);
        }
    }

    @Override
    public StoredObject store(byte[] content) {
        if (content == null) {
            throw new StorageAccessException("Document transfer could not be completed.");
        }
        try (var input = new java.io.ByteArrayInputStream(content)) {
            return store(input, Long.MAX_VALUE);
        } catch (IOException exception) {
            throw new StorageAccessException("Document transfer could not be completed.", exception);
        }
    }

    @Override
    public StoredObject store(InputStream content, long maxBytes) {
        if (content == null) {
            throw new StorageAccessException("Document transfer could not be completed.");
        }
        if (maxBytes < 0) {
            throw new StorageAccessException("Document transfer limit is invalid.");
        }

        Path temporary = null;
        Path destination = null;
        Path reservation = null;
        try {
            temporary = Files.createTempFile(root, ".upload-", ".tmp");
            applyPrivatePermissions(temporary);

            MessageDigest digest = sha256();
            byte[] chunk = new byte[8192];
            long count = 0;
            try (var output = Files.newOutputStream(temporary,
                    java.nio.file.StandardOpenOption.TRUNCATE_EXISTING,
                    java.nio.file.StandardOpenOption.WRITE,
                    java.nio.file.StandardOpenOption.SYNC)) {
                int read;
                while ((read = content.read(chunk)) != -1) {
                    if (read == 0) {
                        throw new StorageAccessException("Document transfer did not make progress.");
                    }
                    count += read;
                    if (count > maxBytes) {
                        throw new StorageAccessException("Document transfer exceeds the size limit.");
                    }
                    digest.update(chunk, 0, read);
                    output.write(chunk, 0, read);
                }
            }
            if (count == 0) {
                throw new StorageAccessException("The uploaded document is empty.");
            }
            ensureRegularNoLink(temporary);
            applyPrivatePermissions(temporary);

            String sha256 = HexFormat.of().formatHex(digest.digest());
            for (int attempt = 0; attempt < COLLISION_RETRIES; attempt++) {
                UUID candidate = keySupplier.get();
                if (candidate == null || candidate.version() != 4 || candidate.variant() != 2) {
                    throw new StorageAccessException("Document storage key generation failed.");
                }
                String key = candidate.toString();
                destination = resolve(key);
                reservation = root.resolve(key + ".lock").normalize();
                if (!reservation.startsWith(root) || reservation.equals(root)) {
                    throw new StorageAccessException("Invalid storage key.");
                }
                try {
                    Files.createFile(reservation);
                    applyPrivatePermissions(reservation);
                } catch (FileAlreadyExistsException collision) {
                    reservation = null;
                    destination = null;
                    continue;
                }
                if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) {
                    deleteBestEffort(reservation);
                    reservation = null;
                    destination = null;
                    continue;
                }

                try {
                    moveIntoPlace(temporary, destination);
                    temporary = null;
                    ensureRegularNoLink(destination);
                    applyPrivatePermissions(destination);
                    deleteBestEffort(reservation);
                    reservation = null;
                    return new StoredObject(key, count, sha256);
                } catch (IOException exception) {
                    deleteBestEffort(destination);
                    deleteBestEffort(reservation);
                    reservation = null;
                    destination = null;
                    throw exception;
                }
            }
            throw new StorageAccessException("Document storage key collision limit reached.");
        } catch (StorageAccessException exception) {
            deleteBestEffort(temporary);
            deleteBestEffort(destination);
            deleteBestEffort(reservation);
            throw exception;
        } catch (IOException exception) {
            deleteBestEffort(temporary);
            deleteBestEffort(destination);
            deleteBestEffort(reservation);
            throw new StorageAccessException("Document storage is unavailable.", exception);
        } finally {
            deleteBestEffort(temporary);
            deleteBestEffort(reservation);
        }
    }

    @Override
    public byte[] retrieve(String storageKey) {
        return retrieveVerified(storageKey, -1, null);
    }

    @Override
    public byte[] retrieveVerified(String storageKey, long expectedSize, String expectedSha256) {
        Path resolved = resolve(storageKey);
        try {
            ensureRegularNoLink(resolved);
            BasicFileAttributes attributes = Files.readAttributes(
                    resolved, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            long actualSize = attributes.size();
            if (expectedSize >= 0 && actualSize != expectedSize) {
                throw new StorageAccessException("Stored document size mismatch.");
            }

            MessageDigest digest = sha256();
            ByteArrayOutputStream output = new ByteArrayOutputStream(
                    expectedSize >= 0 && expectedSize <= Integer.MAX_VALUE
                            ? (int) expectedSize
                            : 8192
            );
            byte[] chunk = new byte[8192];
            long count = 0;
            try (InputStream input = Files.newInputStream(resolved)) {
                int read;
                while ((read = input.read(chunk)) != -1) {
                    if (read == 0) {
                        throw new StorageAccessException("Stored document read did not make progress.");
                    }
                    count += read;
                    if (count > Integer.MAX_VALUE) {
                        throw new StorageAccessException("Stored document is too large to return.");
                    }
                    digest.update(chunk, 0, read);
                    output.write(chunk, 0, read);
                }
            }
            if (count == 0) {
                throw new StorageAccessException("Stored document is empty.");
            }
            if (expectedSize >= 0 && count != expectedSize) {
                throw new StorageAccessException("Stored document size mismatch.");
            }
            if (expectedSha256 != null
                    && !expectedSha256.equals(HexFormat.of().formatHex(digest.digest()))) {
                throw new StorageAccessException("Stored document checksum mismatch.");
            }
            return output.toByteArray();
        } catch (StorageAccessException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new StorageAccessException("Stored document could not be read.", exception);
        }
    }

    @Override
    public boolean exists(String storageKey) {
        try {
            Path resolved = resolve(storageKey);
            if (!Files.exists(resolved, LinkOption.NOFOLLOW_LINKS)) return false;
            ensureRegularNoLink(resolved);
            return true;
        } catch (StorageAccessException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new StorageAccessException("Stored document could not be checked.", exception);
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            Path resolved = resolve(storageKey);
            BasicFileAttributes attributes;
            if (!Files.exists(resolved, LinkOption.NOFOLLOW_LINKS)) return;
            attributes = Files.readAttributes(resolved, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (attributes.isSymbolicLink() || !attributes.isRegularFile()) {
                throw new StorageAccessException("Stored document is unsafe.");
            }
            Files.deleteIfExists(resolved);
        } catch (StorageAccessException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new StorageAccessException("Stored document could not be deleted.", exception);
        }
    }

    private Path resolve(String storageKey) {
        if (storageKey == null || !storageKey.matches(STORAGE_KEY_PATTERN)) {
            throw new StorageAccessException("Invalid storage key.");
        }
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root) || resolved.equals(root)) {
            throw new StorageAccessException("Invalid storage key.");
        }
        return resolved;
    }

    private void moveIntoPlace(Path temporary, Path destination) throws IOException {
        try {
            Files.move(temporary, destination,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, destination);
        }
    }

    private void ensureRegularNoLink(Path path) throws IOException {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new StorageAccessException("Stored document could not be found.");
        }
        BasicFileAttributes attributes =
                Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (attributes.isSymbolicLink() || !attributes.isRegularFile()) {
            throw new StorageAccessException("Stored document is unsafe.");
        }
        Path real = path.toRealPath(LinkOption.NOFOLLOW_LINKS).normalize();
        if (!real.startsWith(root)) {
            throw new StorageAccessException("Stored document is outside the storage root.");
        }
    }

    private void applyPrivatePermissions(Path path) throws IOException {
        try {
            Files.setPosixFilePermissions(path, PRIVATE_PERMISSIONS);
        } catch (UnsupportedOperationException ignored) {
            // Windows and other non-POSIX filesystems do not expose POSIX permissions.
        } catch (SecurityException exception) {
            throw new IOException("Could not apply restrictive document permissions.", exception);
        }
    }

    private void deleteBestEffort(Path path) {
        if (path == null) return;
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Cleanup is best effort for a failed write.
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

}
