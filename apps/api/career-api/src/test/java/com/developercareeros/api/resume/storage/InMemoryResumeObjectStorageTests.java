package com.developercareeros.api.resume.storage;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.developercareeros.api.resume.storage.StorageException.Code.*;
import static org.assertj.core.api.Assertions.*;

class InMemoryResumeObjectStorageTests {
    private final StorageProperties properties = new StorageProperties(true, StorageProperties.Provider.MEMORY,
            10485760, List.of(DocumentFormat.PDF, DocumentFormat.DOCX), "quarantine/", "verified/", null,
            new StorageProperties.Staging(5368709120L, 3));
    private final InMemoryResumeObjectStorage storage = new InMemoryResumeObjectStorage(properties);

    @Test
    void writesObservedBytesAndReadsExactVersion() throws Exception {
        UUID operation = UUID.randomUUID();
        var metadata = storage.writeQuarantine(operation, DocumentFormat.PDF, stream("abc"),
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(metadata).isEqualTo(storage.findQuarantine(operation));
        assertThat(metadata.sizeBytes()).isEqualTo(3);
        assertThat(metadata.sha256()).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(storage.metadata(metadata.id())).isEqualTo(metadata);
        try (InputStream read = storage.read(metadata.id())) {
            assertThat(read.readAllBytes()).containsExactly("abc".getBytes(StandardCharsets.UTF_8));
        }
        assertThat(metadata.toString()).doesNotContain(metadata.id().key(), metadata.sha256());
    }

    @Test
    void enforcesExactMaximumAndRejectsOneExtraByte() {
        byte[] maximum = new byte[10485760];
        assertThat(storage.writeQuarantine(UUID.randomUUID(), DocumentFormat.DOCX,
                new ByteArrayInputStream(maximum), null).sizeBytes()).isEqualTo(10485760);
        UUID rejected = UUID.randomUUID();
        assertCode(OBJECT_TOO_LARGE, () -> storage.writeQuarantine(rejected, DocumentFormat.PDF,
                new ByteArrayInputStream(new byte[10485761]), null));
        assertCode(OBJECT_NOT_FOUND, () -> storage.findQuarantine(rejected));
        assertCode(INCOMPLETE_TRANSFER, () -> storage.writeQuarantine(UUID.randomUUID(), DocumentFormat.PDF, stream(""), null));
    }

    @Test
    void cleansUpFailedTransfersAndAllowsRetry() {
        UUID operation = UUID.randomUUID();
        boolean[] closed = {false};
        InputStream broken = new InputStream() {
            int calls;
            @Override public int read() throws IOException { throw new IOException("private details"); }
            @Override public int read(byte[] b, int off, int len) throws IOException {
                if (calls++ == 0) { b[off] = 1; return 1; }
                throw new IOException("private details");
            }
            @Override public void close() { closed[0] = true; }
        };
        assertThatThrownBy(() -> storage.writeQuarantine(operation, DocumentFormat.PDF, broken, null))
                .isInstanceOf(StorageException.class).hasMessageNotContaining("private details")
                .extracting(ex -> ((StorageException) ex).getCode()).isEqualTo(INCOMPLETE_TRANSFER);
        assertThat(closed[0]).isTrue();
        assertCode(OBJECT_NOT_FOUND, () -> storage.findQuarantine(operation));
        assertThat(storage.writeQuarantine(operation, DocumentFormat.PDF, stream("retry"), null).sizeBytes()).isEqualTo(5);
    }

    @Test
    void closeFailureAndChecksumMismatchNeverPublish() {
        UUID operation = UUID.randomUUID();
        InputStream failedClose = new ByteArrayInputStream(new byte[]{1}) {
            @Override public void close() throws IOException { throw new IOException("close failed"); }
        };
        assertCode(INCOMPLETE_TRANSFER, () -> storage.writeQuarantine(operation, DocumentFormat.PDF, failedClose, null));
        assertCode(OBJECT_NOT_FOUND, () -> storage.findQuarantine(operation));
        assertCode(CHECKSUM_MISMATCH, () -> storage.writeQuarantine(operation, DocumentFormat.PDF, stream("abc"), "0".repeat(64)));
        assertCode(OBJECT_NOT_FOUND, () -> storage.findQuarantine(operation));
    }

    @Test
    void promotionPinsSourceAndDeletionCannotTouchVerifiedVersions() throws Exception {
        UUID writeId = UUID.randomUUID();
        var source = storage.writeQuarantine(writeId, DocumentFormat.PDF, stream("content"), null);
        UUID promotionId = UUID.randomUUID();
        var verified = storage.promote(source.id(), promotionId);
        assertThat(verified).isEqualTo(storage.findVerified(promotionId));
        assertThat(verified.sha256()).isEqualTo(source.sha256());
        assertThat(verified.id()).isNotEqualTo(source.id());
        assertCode(OBJECT_ALREADY_EXISTS, () -> storage.promote(source.id(), promotionId));
        assertCode(INVALID_OBJECT_IDENTITY, () -> storage.deleteTemporary(verified.id()));
        storage.deleteTemporary(source.id());
        assertCode(OBJECT_NOT_FOUND, () -> storage.read(source.id()));
        assertCode(OBJECT_NOT_FOUND, () -> storage.deleteTemporary(source.id()));
        try (InputStream read = storage.read(verified.id())) {
            assertThat(read.readAllBytes()).containsExactly("content".getBytes(StandardCharsets.UTF_8));
        }
        assertCode(OBJECT_ALREADY_EXISTS, () -> storage.writeQuarantine(writeId, DocumentFormat.PDF, stream("replacement"), null));
    }

    @Test
    void rejectsDuplicatesInvalidIdentitiesAndUnsupportedFormats() {
        UUID operation = UUID.randomUUID();
        var stored = storage.writeQuarantine(operation, DocumentFormat.PDF, stream("one"), null);
        boolean[] closed = {false};
        InputStream duplicate = new ByteArrayInputStream(new byte[]{1}) {
            @Override public void close() { closed[0] = true; }
        };
        assertCode(OBJECT_ALREADY_EXISTS, () -> storage.writeQuarantine(operation, DocumentFormat.PDF, duplicate, null));
        assertThat(closed[0]).isTrue();
        assertCode(INVALID_OBJECT_IDENTITY, () -> storage.metadata(new StoredObjectId("foreign", stored.id().key(), stored.id().versionId())));
        assertCode(INVALID_OBJECT_IDENTITY, () -> storage.findQuarantine(new UUID(0, 0)));
        assertCode(INVALID_OBJECT_IDENTITY, () -> new StoredObjectId("", "secret-key", "version"));
        assertCode(UNSUPPORTED_FORMAT, () -> storage.writeQuarantine(UUID.randomUUID(), null, stream("a"), null));
    }

    @Test
    void concurrentDuplicateWritesPublishOnlyOneObject() throws Exception {
        UUID operation = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptWrite(start, operation));
            var second = executor.submit(() -> attemptWrite(start, operation));
            start.countDown();
            assertThat(List.of(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("stored", "duplicate");
            assertThat(storage.findQuarantine(operation).sizeBytes()).isEqualTo(1);
        }
    }

    private String attemptWrite(CountDownLatch start, UUID operation) throws InterruptedException {
        start.await();
        try {
            storage.writeQuarantine(operation, DocumentFormat.PDF, stream("x"), null);
            return "stored";
        } catch (StorageException ex) {
            if (ex.getCode() != OBJECT_ALREADY_EXISTS) throw ex;
            return "duplicate";
        }
    }

    private static InputStream stream(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }

    private static void assertCode(StorageException.Code code, org.assertj.core.api.ThrowableAssert.ThrowingCallable operation) {
        assertThatThrownBy(operation).isInstanceOf(StorageException.class)
                .extracting(ex -> ((StorageException) ex).getCode()).isEqualTo(code);
    }
}
