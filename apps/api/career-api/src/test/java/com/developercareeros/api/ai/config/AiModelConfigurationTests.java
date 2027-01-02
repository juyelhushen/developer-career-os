package com.developercareeros.api.ai.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.ai.model.ollama.autoconfigure.OllamaChatProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class AiModelConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(AiModelConfiguration.class);

    @Test
    void bindsSensibleDefaultsWithoutResolvingAnOllamaModelDigest() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            AiModelProperties properties = context.getBean(AiModelProperties.class);
            assertThat(properties.provider()).isEqualTo(AiModelProperties.Provider.OLLAMA);
            assertThat(properties.model()).isEqualTo("llama3.2");
            assertThat(properties.baseUrl()).isEqualTo("http://localhost:11434");
            assertThat(properties.generation().temperature()).isZero();
            assertThat(properties.generation().seed()).isNull();
            assertThat(properties.identity().resolvedModelDigest()).isNull();
            assertThat(properties.identity().configuredModelTag()).isEqualTo("llama3.2");
        });
    }

    @Test
    void bindsModelAndGenerationOverridesAndOptionalDeploymentIdentity() {
        contextRunner.withPropertyValues(
                "app.ai.provider=OLLAMA",
                "app.ai.model=llama3.2:instruct",
                "app.ai.base-url=https://ollama.example.test:11434",
                "app.ai.generation.temperature=0.25",
                "app.ai.generation.seed=42",
                "app.ai.deployment-id=resume-ai-prod",
                "app.ai.resolved-model-digest=sha256:example-digest"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            AiModelProperties properties = context.getBean(AiModelProperties.class);
            assertThat(properties.generation().temperature()).isEqualTo(0.25);
            assertThat(properties.generation().seed()).isEqualTo(42);
            assertThat(properties.identity()).isEqualTo(new AiModelIdentity(
                    AiModelProperties.Provider.OLLAMA,
                    "llama3.2:instruct",
                    java.net.URI.create("https://ollama.example.test:11434"),
                    "resume-ai-prod",
                    "sha256:example-digest"
            ));
        });
    }

    @Test
    void rejectsUnsupportedProviderAndInvalidGenerationOrEndpointSettings() {
        contextRunner.withPropertyValues("app.ai.provider=OPENAI")
                .run(context -> assertThat(context).hasFailed());
        contextRunner.withPropertyValues("app.ai.generation.temperature=-0.1")
                .run(context -> assertThat(context).hasFailed());
        contextRunner.withPropertyValues("app.ai.generation.temperature=2.1")
                .run(context -> assertThat(context).hasFailed());
        contextRunner.withPropertyValues("app.ai.generation.seed=-1")
                .run(context -> assertThat(context).hasFailed());
        contextRunner.withPropertyValues("app.ai.base-url=https://user:secret@ollama.example.test")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure().getMessage()).doesNotContain("secret");
                });
    }

    @Test
    void springAi211OllamaPropertiesBindTemperatureAndOptionalSeed() {
                new ApplicationContextRunner()
                        .withUserConfiguration(NativeOllamaPropertiesConfiguration.class)
                        .withPropertyValues(
                                "spring.ai.ollama.chat.temperature=0.0",
                                "spring.ai.ollama.chat.seed=23"
                        )
                        .run(context -> {
                            assertThat(context).hasNotFailed();
                            OllamaChatProperties properties = context.getBean(OllamaChatProperties.class);
                            assertThat(properties.toOptions().getTemperature()).isZero();
                            assertThat(properties.toOptions().getSeed()).isEqualTo(23);
                        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(OllamaChatProperties.class)
    static class NativeOllamaPropertiesConfiguration {
    }
}
