package com.developercareeros.api.resume.storage.persistence;

public interface StorageScanEvidenceOperations {
    StorageScanEvidenceResult record(StorageScanEvidenceCommand command);
}
