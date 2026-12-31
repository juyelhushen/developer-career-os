package com.developercareeros.api.resume.storage;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalDocumentStorageServiceTests {
    @TempDir
    Path tempDir;

    @Test
    void storesRetrievesChecksAndDeletesOpaqueObject() {
        var service = service(tempDir.resolve("objects"));
        byte[] content = "private document bytes".getBytes();

        var stored = service.store(content);

        assertThat(stored.storageKey()).matches("[0-9a-f-]{36}");
        assertThat(stored.sizeBytes()).isEqualTo(content.length);
        assertThat(stored.sha256()).isEqualTo(sha256(content));
        assertThat(service.exists(stored.storageKey())).isTrue();
        assertThat(service.retrieve(stored.storageKey())).containsExactly(content);
        service.delete(stored.storageKey());
        assertThat(service.exists(stored.storageKey())).isFalse();
    }

    @Test
    void rejectsPathTraversalKeys() {
        var service = service(tempDir.resolve("objects"));

        assertThatThrownBy(() -> service.retrieve("../../outside"))
                .isInstanceOf(StorageAccessException.class);
    }

    @Test
    void mapsFilesystemFailuresWithoutReturningPathDetails() throws Exception {
        Path rootAsFile = tempDir.resolve("not-a-directory");
        Files.writeString(rootAsFile, "file");

        assertThatThrownBy(() -> service(rootAsFile))
                .isInstanceOf(StorageAccessException.class)
                .hasMessage("Document storage is unavailable.");
    }

    @Test
    void collisionGeneratesNewKeyAndNeverOverwritesExistingObject() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        AtomicInteger calls = new AtomicInteger();
        var service = new LocalDocumentStorageService(
                properties(tempDir.resolve("objects")),
                () -> calls.getAndIncrement() == 0 ? first : second
        );

        var original = service.store(new byte[]{1, 2, 3});

        calls.set(0);
        AtomicInteger retry = new AtomicInteger();
        var collisionService = new LocalDocumentStorageService(
                properties(tempDir.resolve("objects")),
                () -> retry.getAndIncrement() == 0 ? first : second
        );
        var replacement = collisionService.store(new byte[]{4, 5, 6});

        assertThat(replacement.storageKey()).isEqualTo(second.toString());
        assertThat(original.storageKey()).isEqualTo(first.toString());
        assertThat(collisionService.retrieve(original.storageKey())).containsExactly(1, 2, 3);
        assertThat(collisionService.retrieve(replacement.storageKey())).containsExactly(4, 5, 6);
    }

    @Test
    void partialWriteIsRemovedWithoutLeavingDestination() throws Exception {
        Path root = tempDir.resolve("objects");
        var service = service(root);
        InputStream partial = new InputStream() {
            private int position;
            @Override
            public int read() throws IOException {
                if (position++ == 2) throw new IOException("simulated partial write");
                return position;
            }
        };

        assertThatThrownBy(() -> service.store(partial, 1024))
                .isInstanceOf(StorageAccessException.class);
        try (var files = Files.list(root)) {
            assertThat(files.toList()).isEmpty();
        }
    }

    @Test
    void rejectsSymlinkTargetsWhenSupported() throws Exception {
        Path root = tempDir.resolve("objects");
        var service = service(root);
        String key = UUID.randomUUID().toString();
        Path outside = tempDir.resolve("outside");
        Files.write(outside, new byte[]{7});
        try {
            Files.createSymbolicLink(root.resolve(key), outside);
        } catch (IOException | UnsupportedOperationException | SecurityException exception) {
            Assumptions.assumeTrue(false, "Symbolic links are not supported: " + exception.getMessage());
        }

        assertThatThrownBy(() -> service.retrieve(key))
                .isInstanceOf(StorageAccessException.class)
                .hasMessageContaining("unsafe");
    }

    @Test
    void reportsMissingObjectsIndependentlyOfSymlinkSupport() {
        var service = service(tempDir.resolve("objects"));
        String key = UUID.randomUUID().toString();

        assertThatThrownBy(() -> service.retrieve(key))
                .isInstanceOf(StorageAccessException.class)
                .hasMessage("Stored document could not be found.");
    }

    @Test
    void rejectsChecksumAndSizeMismatchBeforeReturningBytes() {
        var service = service(tempDir.resolve("objects"));
        byte[] content = "verified content".getBytes();
        var stored = service.store(content);

        assertThatThrownBy(() -> service.retrieveVerified(
                stored.storageKey(), stored.sizeBytes() + 1, stored.sha256()))
                .isInstanceOf(StorageAccessException.class)
                .hasMessage("Stored document size mismatch.");
        assertThatThrownBy(() -> service.retrieveVerified(
                stored.storageKey(), stored.sizeBytes(), "0".repeat(64)))
                .isInstanceOf(StorageAccessException.class)
                .hasMessage("Stored document checksum mismatch.");
    }

    private static StorageProperties properties(Path root) {
        return new StorageProperties(false, null, StorageProperties.HARD_MAX_BYTES,
                List.of(DocumentFormat.PDF, DocumentFormat.DOCX), "quarantine/", "verified/",
                root, Duration.ofHours(24), Duration.ofHours(1), false, null,
                new StorageProperties.Staging(StorageProperties.MAX_STAGING_BYTES,
                        StorageProperties.MAX_STAGING_OPERATIONS));
    }

    private static LocalDocumentStorageService service(Path root) {
        return new LocalDocumentStorageService(properties(root));
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
