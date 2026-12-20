package com.developercareeros.api.identity;

import com.developercareeros.api.identity.config.IdentityProperties;
import com.developercareeros.api.identity.config.ResendConfiguration;
import com.developercareeros.api.identity.config.ResendProperties;
import com.developercareeros.api.identity.service.EmailVerificationSender;
import com.developercareeros.api.identity.service.PasswordResetSender;
import com.developercareeros.api.identity.IdentityTestConfiguration.TestIdentityEmailSender;
import com.developercareeros.api.identity.service.impl.ResendEmailSender;
import com.developercareeros.api.identity.service.impl.DevelopmentVerificationSender;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResendConfigurationTests {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ResendConfiguration.class, IdentityTestConfiguration.class)
            .withBean(IdentityProperties.class, () -> new IdentityProperties(
                    Duration.ofHours(24), Duration.ofMinutes(30), Duration.ofDays(30),
                    5, Duration.ofMinutes(15), null, null))
            .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"));

    @Test
    void developmentVerificationLoggingIsExcludedFromProductionAndOtherSenders() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(DevelopmentVerificationSender.class);
        runner.withInitializer(context -> context.getEnvironment().setActiveProfiles("dev"))
                .run(context -> assertThat(context).hasSingleBean(DevelopmentVerificationSender.class));
        for (String[] profiles : new String[][]{
                {"prod"}, {"dev", "prod"}, {"dev", "resend"}, {"dev", "test"}}) {
            runner.withInitializer(context -> context.getEnvironment().setActiveProfiles(profiles))
                    .run(context -> assertThat(context).doesNotHaveBean(DevelopmentVerificationSender.class));
        }
    }

    @Test
    void productionUsesResendForBothSenderInterfaces() {
        contextRunner.withPropertyValues(
                "app.identity.email.api-key=test-key",
                "app.identity.email.from-email=sender@example.test",
                "app.identity.email.frontend-base-url=https://app.example.test"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(EmailVerificationSender.class);
            assertThat(context).hasSingleBean(PasswordResetSender.class);
            assertThat(context.getBean(EmailVerificationSender.class)).isInstanceOf(ResendEmailSender.class);
            assertThat(context.getBean(PasswordResetSender.class)).isSameAs(context.getBean(EmailVerificationSender.class));
            assertThat(context).doesNotHaveBean(TestIdentityEmailSender.class);
        });
    }

    @Test
    void productionAndExplicitResendFailWhenRequiredSettingsAreMissing() {
        for (String profile : new String[]{"resend", "prod"}) {
            ApplicationContextRunner runner = contextRunner
                    .withInitializer(context -> context.getEnvironment().setActiveProfiles(profile));
            runner.withPropertyValues(
                    "app.identity.email.api-key=",
                    "app.identity.email.from-email=sender@example.test",
                    "app.identity.email.frontend-base-url=https://app.example.test"
            ).run(context -> assertThat(context).hasFailed());
            runner.withPropertyValues(
                    "app.identity.email.api-key=test-key",
                    "app.identity.email.from-email=",
                    "app.identity.email.frontend-base-url=https://app.example.test"
            ).run(context -> assertThat(context).hasFailed());
            runner.withPropertyValues(
                    "app.identity.email.api-key=test-key",
                    "app.identity.email.from-email=sender@example.test",
                    "app.identity.email.frontend-base-url="
            ).run(context -> assertThat(context).hasFailed());
        }
    }

    @Test
    void propertiesNeverExposeSecretAndRejectUnsafeFrontendUrls() {
        assertThat(new ResendProperties("test-key", "sender@example.test", "https://app.example.test").toString())
                .doesNotContain("test-key");
        assertThatThrownBy(() -> new ResendProperties("test-key", "sender@example.test",
                "https://example.test/?token=example-token"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("example-token");
    }

    @Test
    void explicitDevelopmentResendUsesBothSenderInterfaces() {
        contextRunner.withInitializer(context -> context.getEnvironment().setActiveProfiles("dev", "resend"))
                .withPropertyValues(
                        "app.identity.email.api-key=test-key",
                        "app.identity.email.from-email=sender@example.test",
                        "app.identity.email.frontend-base-url=http://localhost:5173"
                ).run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(EmailVerificationSender.class);
                    assertThat(context).hasSingleBean(PasswordResetSender.class);
                    assertThat(context.getBean(EmailVerificationSender.class)).isInstanceOf(ResendEmailSender.class);
                    assertThat(context.getBean(PasswordResetSender.class)).isSameAs(context.getBean(EmailVerificationSender.class));
                    assertThat(context).doesNotHaveBean(TestIdentityEmailSender.class);
                });
    }

    @Test
    void testProfileSelectsOnlyTestSenderWithoutResendCredentials() {
        for (String[] profiles : new String[][]{{"test"}, {"test", "dev"}, {"test", "prod", "resend"}}) {
            contextRunner.withInitializer(context -> context.getEnvironment().setActiveProfiles(profiles))
                    .withPropertyValues(
                            "app.identity.email.api-key=",
                            "app.identity.email.from-email=",
                            "app.identity.email.frontend-base-url="
                    ).run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).hasSingleBean(EmailVerificationSender.class);
                        assertThat(context).hasSingleBean(PasswordResetSender.class);
                        assertThat(context.getBean(EmailVerificationSender.class)).isInstanceOf(TestIdentityEmailSender.class);
                        assertThat(context.getBean(PasswordResetSender.class)).isSameAs(context.getBean(EmailVerificationSender.class));
                        assertThat(context).doesNotHaveBean(ResendEmailSender.class);
                        assertThat(context).doesNotHaveBean(ResendProperties.class);
                    });
        }
    }

    @Test
    void resendProfileRequiresConfigurationAndLimitsInsecureUrls() {
        ApplicationContextRunner resend = contextRunner
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("resend"));
        resend.run(context -> assertThat(context).hasFailed());
        resend.withPropertyValues(
                "app.identity.email.api-key=test-key",
                "app.identity.email.from-email=sender@example.test",
                "app.identity.email.frontend-base-url=http://localhost:5173"
        ).run(context -> assertThat(context).hasFailed());
        contextRunner.withInitializer(context -> context.getEnvironment().setActiveProfiles("dev", "resend"))
                .withPropertyValues(
                        "app.identity.email.api-key=test-key",
                        "app.identity.email.from-email=sender@example.test",
                        "app.identity.email.frontend-base-url=http://example.test"
                ).run(context -> assertThat(context).hasFailed());
        contextRunner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod", "dev"))
                .withPropertyValues(
                "app.identity.email.api-key=test-key",
                "app.identity.email.from-email=sender@example.test",
                "app.identity.email.frontend-base-url=http://localhost:5173"
        ).run(context -> assertThat(context).hasFailed());
    }
}
