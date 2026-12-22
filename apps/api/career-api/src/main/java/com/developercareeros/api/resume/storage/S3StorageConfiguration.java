package com.developercareeros.api.resume.storage;

import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

@Configuration
@Conditional(S3StorageConfiguration.EnabledS3.class)
public class S3StorageConfiguration {

    @Bean(destroyMethod = "close")
    S3Client s3Client(StorageProperties properties) {
        return S3Client.builder()
                .region(Region.of(properties.s3().region()))
                .build();
    }

    static class EnabledS3 implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            Binder binder = Binder.get(context.getEnvironment());
            return binder.bind("app.resume.storage.enabled", Boolean.class).orElse(false)
                    && binder.bind("app.resume.storage.provider", StorageProperties.Provider.class)
                    .orElse(null) == StorageProperties.Provider.S3;
        }
    }
}
