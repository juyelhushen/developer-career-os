package com.developercareeros.api.resume.storage;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.Profiles;
import java.util.Arrays;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StorageProperties.class)
public class StorageConfiguration {
    private static final Logger log = LoggerFactory.getLogger(StorageConfiguration.class);

    @Bean
    ResumeObjectStorage resumeObjectStorage(StorageProperties properties, Environment environment) {
        Binder binder = Binder.get(environment);
        if (binder.bind("nextrole.storage.s3", Bindable.mapOf(String.class, String.class)).isBound()
                || binder.bind("app.resume.storage.region", String.class).isBound()
                || hasLegacyEnvironmentProperties(environment)) {
            throw new IllegalStateException("Legacy storage settings are unsupported; use app.resume.storage.s3.");
        }
        if (environment.acceptsProfiles(Profiles.of("prod"))
                && !binder.bind("app.resume.storage.enabled", Boolean.class).isBound()) {
            throw new IllegalStateException("Production must explicitly configure app.resume.storage.enabled.");
        }
        boolean local = environment.acceptsProfiles(Profiles.of("dev | test"))
                && Arrays.stream(environment.getActiveProfiles()).allMatch(profile -> profile.equals("dev") || profile.equals("test"));
        if (properties.provider() == StorageProperties.Provider.MEMORY && !local) {
            throw new IllegalStateException("In-memory resume storage is permitted only in development or test, never production.");
        }
        if (!properties.enabled()) return new DisabledResumeObjectStorage();
        if (properties.provider() == StorageProperties.Provider.MEMORY) return new InMemoryResumeObjectStorage(properties);
        log.warn("S3 storage adapter is not implemented; resume storage operations are unavailable.");
        return new DisabledResumeObjectStorage();
    }

    private boolean hasLegacyEnvironmentProperties(Environment environment) {
        if (!(environment instanceof ConfigurableEnvironment configurable)) return false;
        for (var source : configurable.getPropertySources()) {
            if (source instanceof EnumerablePropertySource<?> enumerable) {
                for (String name : enumerable.getPropertyNames()) {
                    if (name.toUpperCase(Locale.ROOT).startsWith("NEXTROLE_STORAGE_S3_")) return true;
                }
            }
        }
        return false;
    }
}
