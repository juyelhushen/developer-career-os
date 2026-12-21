package com.developercareeros.api.resume.storage;

public class StorageException extends RuntimeException {
    public enum Code {
        OBJECT_NOT_FOUND, OBJECT_ALREADY_EXISTS, OBJECT_TOO_LARGE, STORAGE_UNAVAILABLE,
        CHECKSUM_MISMATCH, INVALID_OBJECT_IDENTITY, INCOMPLETE_TRANSFER, UNSUPPORTED_FORMAT
    }

    private final Code code;

    public StorageException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public StorageException(Code code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public Code getCode() { return code; }
}
