package com.developercareeros.api.resume.storage.persistence;

public enum StorageOperationStatus {
    RESERVED, IN_PROGRESS, COMPLETED, FAILED_RETRYABLE, RECONCILIATION_REQUIRED, FAILED_FINAL, EXPIRED
}
