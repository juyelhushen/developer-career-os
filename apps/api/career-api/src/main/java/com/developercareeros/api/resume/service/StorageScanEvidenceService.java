package com.developercareeros.api.resume.service;

import com.developercareeros.api.resume.storage.persistence.StorageScanEvidenceCommand;
import com.developercareeros.api.resume.storage.persistence.StorageScanEvidenceOperations;
import com.developercareeros.api.resume.storage.persistence.StorageScanEvidenceResult;
import com.developercareeros.api.resume.storage.persistence.StorageScanEvidenceUnavailableException;
import com.developercareeros.api.resume.storage.persistence.StorageScannerProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Service
public class StorageScanEvidenceService {
    private final StorageScannerProperties properties;
    private final ObjectProvider<StorageScanEvidenceOperations> operations;

    public StorageScanEvidenceService(StorageScannerProperties properties,
                                      ObjectProvider<StorageScanEvidenceOperations> operations) {
        this.properties = properties;
        this.operations = operations;
    }

    public StorageScanEvidenceResult record(StorageScanEvidenceCommand command) {
        properties.requireSettings();
        StorageScanEvidenceOperations client = operations.getIfAvailable();
        if (client == null) {
            throw new StorageScanEvidenceUnavailableException("Trusted scan evidence is unavailable.");
        }
        return client.record(command);
    }
}
