package com.developercareeros.api.resume.storage;

import com.developercareeros.api.resume.service.ResumeUploadProperties;
import com.developercareeros.api.resume.storage.persistence.StorageScannerProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.util.unit.DataSize;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({
        StorageProperties.class,
        ResumeUploadProperties.class,
        StorageScannerProperties.class
})
@EnableScheduling
public class ResumeStorageConfiguration {
    @Bean
    InitializingBean resumeMultipartSizeValidator(
            Environment environment,
            ResumeUploadProperties uploadProperties,
            StorageProperties storageProperties
    ) {
        return () -> {
            DataSize configuredUpload = environment.getProperty(
                    "spring.servlet.multipart.max-file-size",
                    DataSize.class,
                    DataSize.ofBytes(-1)
            );
            DataSize configuredRequest = environment.getProperty(
                    "spring.servlet.multipart.max-request-size",
                    DataSize.class,
                    DataSize.ofBytes(-1)
            );
            DataSize authoritative = uploadProperties.getMaxSize();
            if (configuredUpload.toBytes() >= 0
                    && configuredUpload.toBytes() != authoritative.toBytes()) {
                throw new IllegalStateException(
                        "Spring multipart max-file-size must equal app.documents.upload.max-size."
                );
            }
            if (configuredRequest.toBytes() >= 0
                    && configuredRequest.toBytes() < authoritative.toBytes()) {
                throw new IllegalStateException(
                        "Spring multipart max-request-size must be at least app.documents.upload.max-size."
                );
            }
            if (storageProperties.maxFileSize() != authoritative.toBytes()) {
                throw new IllegalStateException(
                        "app.resume.storage.max-file-size must equal app.documents.upload.max-size."
                );
            }
        };
    }
}
