package com.developercareeros.api.resume.storage;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import org.mockito.MockedStatic;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class S3StorageConfigurationTests {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(StorageConfiguration.class, S3StorageConfiguration.class);

    @Test
    void disabledStorageNeverCreatesS3Client() {
        runner.withPropertyValues("app.resume.storage.enabled=false", "app.resume.storage.provider=s3")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(S3Client.class));
    }

    @Test
    void enabledS3CreatesClientButNotAWorkingStorageAdapter() {
        for (String region : new String[]{"ap-south-1", "us-west-2"}) {
            runner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                    .withPropertyValues("app.resume.storage.enabled=true", "app.resume.storage.provider=s3",
                            "app.resume.storage.s3.region=" + region,
                            "app.resume.storage.s3.bucket=test-private-bucket")
                    .run(context -> {
                        assertThat(context).hasNotFailed().hasSingleBean(S3Client.class);
                        S3Client client = context.getBean(S3Client.class);
                        assertThat(client.serviceClientConfiguration().region()).isEqualTo(Region.of(region));
                        assertThat(client.serviceClientConfiguration().credentialsProvider())
                                .isInstanceOf(DefaultCredentialsProvider.class);
                        assertThat(context.getBean(ResumeObjectStorage.class)).isInstanceOf(DisabledResumeObjectStorage.class);
                        assertThatThrownBy(() -> context.getBean(ResumeObjectStorage.class).read(null))
                                .isInstanceOf(StorageException.class)
                                .extracting(ex -> ((StorageException) ex).getCode())
                                .isEqualTo(StorageException.Code.STORAGE_UNAVAILABLE);
                    });
        }
    }

    @Test
    void invalidS3SettingsFailContextStartup() {
        for (String[] values : new String[][]{
                {"app.resume.storage.enabled=true", "app.resume.storage.provider=s3"},
                {"app.resume.storage.enabled=true", "app.resume.storage.provider=s3",
                        "app.resume.storage.s3.region=ap-south-1", "app.resume.storage.s3.bucket="}
        }) {
            runner.withPropertyValues(values).run(context -> assertThat(context).hasFailed());
        }
    }

    @Test
    void relaxedProviderBindingSelectsTheSameS3Client() {
        runner.withPropertyValues("app.resume.storage.enabled=true", "app.resume.storage.provider=s-3",
                        "app.resume.storage.s3.region=ap-south-1",
                        "app.resume.storage.s3.bucket=test-private-bucket")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(S3Client.class);
                    assertThat(context.getBean(StorageProperties.class).provider()).isEqualTo(StorageProperties.Provider.S3);
                });
    }

    @Test
    void springClosesClientWhenContextCloses() {
        S3Client client = mock(S3Client.class);
        S3ClientBuilder builder = mock(S3ClientBuilder.class);
        when(builder.region(Region.AP_SOUTH_1)).thenReturn(builder);
        when(builder.build()).thenReturn(client);
        try (MockedStatic<S3Client> factory = mockStatic(S3Client.class)) {
            factory.when(S3Client::builder).thenReturn(builder);
            runner.withPropertyValues("app.resume.storage.enabled=true", "app.resume.storage.provider=s3",
                            "app.resume.storage.s3.region=ap-south-1", "app.resume.storage.s3.bucket=test-private-bucket")
                    .run(context -> assertThat(context).hasNotFailed().hasSingleBean(S3Client.class));
            verify(client).close();
        }
    }
}
