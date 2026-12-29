package com.developercareeros.api.resume.storage.persistence;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.resume-scan", name = "enabled", havingValue = "true")
class StorageScanEvidenceRuntimeConfiguration {
    @Bean(destroyMethod = "close")
    StorageScannerRuntimePool storageScannerRuntimePool(StorageScannerProperties properties) {
        properties.requireSettings();
        return new StorageScannerRuntimePool(properties);
    }

    @Bean
    StorageScanEvidenceOperations storageScanEvidenceOperations(StorageScannerRuntimePool pool) {
        return new PostgresStorageScanEvidenceOperations(pool.dataSource());
    }
}
