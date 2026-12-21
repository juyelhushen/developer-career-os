package com.developercareeros.api.resume.storage;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import java.util.Arrays;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StorageProperties.class)
public class StorageConfiguration {
    @Bean
    ResumeObjectStorage resumeObjectStorage(StorageProperties properties, Environment environment) {
        boolean local = environment.acceptsProfiles(Profiles.of("dev | test"))
                && Arrays.stream(environment.getActiveProfiles()).allMatch(profile -> profile.equals("dev") || profile.equals("test"));
        if (properties.provider() == StorageProperties.Provider.MEMORY && !local) {
            throw new IllegalStateException("In-memory resume storage is permitted only in development or test, never production.");
        }
        if (!properties.enabled()) return new DisabledResumeObjectStorage();
        if (properties.provider() == StorageProperties.Provider.MEMORY) return new InMemoryResumeObjectStorage(properties);
        throw new IllegalStateException("The selected resume storage provider is not implemented.");
    }
}
