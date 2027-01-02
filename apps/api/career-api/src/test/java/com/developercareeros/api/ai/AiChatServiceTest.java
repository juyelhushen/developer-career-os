package com.developercareeros.api.ai;

import com.developercareeros.api.ai.config.AiModelProperties;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
@ActiveProfiles({"test", "ollama-integration"})
@Import({IdentityTestConfiguration.class, OllamaIntegrationTestConfiguration.class})
@Tag("ollama-integration")
public class AiChatServiceTest {

    @Autowired
    private AiChatService aiChatService;

    @Autowired
    private AiModelProperties aiModelProperties;

    @BeforeEach
    void requireOllamaAvailability() {
        OllamaIntegrationTestSupport.requireAvailable(aiModelProperties);
    }

    @Test
    void shouldGenerateResponseFromOllama() {

        String prompt = """
                You are an AI assistant for a developer career platform.
                Explain what a REST API is in exactly three sentences.
                """;

        String response = aiChatService.generate(prompt);

        assertNotNull(response);
        assertFalse(response.isBlank());
    }
}
