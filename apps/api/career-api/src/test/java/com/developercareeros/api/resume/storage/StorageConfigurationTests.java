package com.developercareeros.api.resume.storage;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.io.ByteArrayInputStream;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class StorageConfigurationTests {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(StorageConfiguration.class);

    @Test
    void disabledByDefaultWithoutCredentialsAndFailsExplicitly() {
        runner.withInitializer(context -> context.getEnvironment().setActiveProfiles("dev"))
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(ResumeObjectStorage.class);
                    assertThatThrownBy(() -> context.getBean(ResumeObjectStorage.class).read(null))
                            .isInstanceOf(StorageException.class)
                            .extracting(ex -> ((StorageException) ex).getCode())
                            .isEqualTo(StorageException.Code.STORAGE_UNAVAILABLE);
                });
    }

    @Test
    void memoryIsExplicitAndAllowedOnlyInDevelopmentOrTest() {
        for (String[] profiles : new String[][]{{"dev"}, {"test"}, {"dev", "test"}}) {
            runner.withInitializer(context -> context.getEnvironment().setActiveProfiles(profiles))
                    .withPropertyValues("app.resume.storage.enabled=true", "app.resume.storage.provider=memory")
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context.getBean(ResumeObjectStorage.class)).isInstanceOf(InMemoryResumeObjectStorage.class);
                        assertThat(context.getBean(ResumeObjectStorage.class).writeQuarantine(UUID.randomUUID(),
                                DocumentFormat.PDF, new ByteArrayInputStream(new byte[]{1}), null).sizeBytes()).isEqualTo(1);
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
    void enabledMissingOrUnimplementedProvidersFailRatherThanFallback() {
        runner.withPropertyValues("app.resume.storage.enabled=true").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("app.resume.storage.enabled=true", "app.resume.storage.provider=s3")
                .run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("app.resume.storage.enabled=true", "app.resume.storage.provider=s3",
                "app.resume.storage.region=example-region")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseMessage("The selected resume storage provider is not implemented.");
                });
    }

    @Test
    void rejectsInvalidLimitsFormatsAndPrefixes() {
        for (String property : new String[]{
                "app.resume.storage.max-file-size=0", "app.resume.storage.max-file-size=10485761",
                "app.resume.storage.allowed-formats=EXE", "app.resume.storage.allowed-formats=PDF,PDF",
                "app.resume.storage.quarantine-prefix=../unsafe/", "app.resume.storage.quarantine-prefix=verified/sub/",
                "app.resume.storage.verified-prefix=quarantine/"
        }) {
            runner.withPropertyValues(property).run(context -> assertThat(context).hasFailed());
        }
    }
}
