package com.developercareeros.api.resume.storage;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import software.amazon.awssdk.services.s3.S3Client;

import java.io.ByteArrayInputStream;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class StorageConfigurationTests {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(StorageConfiguration.class, S3StorageConfiguration.class);

    @Test
    void baseIsDisabledWithoutImplicitProviderOrS3Client() {
        runner.run(context -> {
            assertThat(context).hasNotFailed().doesNotHaveBean(S3Client.class);
            StorageProperties properties = context.getBean(StorageProperties.class);
            assertThat(properties.enabled()).isFalse();
            assertThat(properties.provider()).isNull();
            assertThat(properties.staging().maxDiskBytes()).isEqualTo(5368709120L);
            assertThat(properties.staging().maxConcurrentOperations()).isEqualTo(3);
            assertThat(context.getBean(ResumeObjectStorage.class)).isInstanceOf(DisabledResumeObjectStorage.class);
            assertThatThrownBy(() -> context.getBean(ResumeObjectStorage.class).read(null))
                    .isInstanceOf(StorageException.class)
                    .extracting(ex -> ((StorageException) ex).getCode()).isEqualTo(StorageException.Code.STORAGE_UNAVAILABLE);
        });
    }

    @Test
    void explicitlyEnabledMemoryWorksOnlyInDevelopmentOrTest() {
        for (String[] profiles : new String[][]{{"dev"}, {"test"}, {"dev", "test"}}) {
            runner.withInitializer(context -> context.getEnvironment().setActiveProfiles(profiles))
                    .withPropertyValues("app.resume.storage.enabled=true", "app.resume.storage.provider=memory")
                    .run(context -> {
                        assertThat(context).hasNotFailed().doesNotHaveBean(S3Client.class);
                        ResumeObjectStorage storage = context.getBean(ResumeObjectStorage.class);
                        assertThat(storage).isInstanceOf(InMemoryResumeObjectStorage.class);
                        assertThat(storage.writeQuarantine(UUID.randomUUID(), DocumentFormat.PDF,
                                new ByteArrayInputStream(new byte[]{1}), null).sizeBytes()).isEqualTo(1);
                    });
        }
        for (String[] profiles : new String[][]{{"prod"}, {"dev", "prod"}, {"test", "prod"}, {"qa"}, {"dev", "qa"}, {}}) {
            runner.withInitializer(context -> context.getEnvironment().setActiveProfiles(profiles))
                    .withPropertyValues("app.resume.storage.enabled=true", "app.resume.storage.provider=memory")
                    .run(context -> assertThat(context).hasFailed());
        }
        runner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                .withPropertyValues("app.resume.storage.enabled=false", "app.resume.storage.provider=memory")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void productionRequiresAnExplicitDisabledDecisionOrValidEnabledProvider() {
        ApplicationContextRunner prod = runner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"));
        prod.run(context -> assertThat(context).hasFailed());
        prod.withPropertyValues("app.resume.storage.enabled=false").run(context -> {
            assertThat(context).hasNotFailed().doesNotHaveBean(S3Client.class);
            assertThat(context.getBean(ResumeObjectStorage.class)).isInstanceOf(DisabledResumeObjectStorage.class);
        });
        prod.withPropertyValues("app.resume.storage.enabled=true").run(context -> assertThat(context).hasFailed());
        prod.withPropertyValues("app.resume.storage.enabled=true", "app.resume.storage.provider=s3")
                .run(context -> assertThat(context).hasFailed());
        prod.withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("explicit-env",
                                Map.of("APP_RESUME_STORAGE_ENABLED", "false"))))
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(S3Client.class));
    }

    @Test
    void missingAndInvalidProvidersFailWhenEnabled() {
        for (String[] values : new String[][]{
                {"app.resume.storage.enabled=true"},
                {"app.resume.storage.enabled=true", "app.resume.storage.provider=none"},
                {"app.resume.storage.enabled=true", "app.resume.storage.provider=invalid"}
        }) {
            runner.withPropertyValues(values).run(context -> assertThat(context).hasFailed());
        }
    }

    @Test
    void legacyNamespaceIsRejectedInsteadOfSilentlyIgnored() {
        for (String property : new String[]{
                "nextrole.storage.s3.enabled=false",
                "nextrole.storage.s3.region=ap-south-1",
                "nextrole.storage.s3.bucket=old-bucket",
                "app.resume.storage.region=ap-south-1"
        }) {
            runner.withPropertyValues(property).run(context -> assertThat(context).hasFailed());
        }
        runner.withPropertyValues("app.resume.storage.enabled=false", "nextrole.storage.s3.enabled=true")
                .run(context -> assertThat(context).hasFailed());
        runner.withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("legacy-env",
                                Map.of("NEXTROLE_STORAGE_S3_BUCKET", "old-bucket"))))
                .run(context -> assertThat(context).hasFailed());
        runner.withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("old-region-env",
                                Map.of("APP_RESUME_STORAGE_REGION", "ap-south-1"))))
                .run(context -> assertThat(context).hasFailed());
    }
}
