package com.developercareeros.api.ai;

import com.developercareeros.api.identity.IdentityTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
@ActiveProfiles("test")
@Import(IdentityTestConfiguration.class)
public class AiChatServiceTest {

    @Autowired
    private AiChatService aiChatService;

    @Test
    void shouldGenerateResponseFromOllama() {

        String prompt = """
                You are an AI assistant for a developer career platform.
                Explain what a REST API is in exactly three sentences.
                """;

        String response = aiChatService.generate(prompt);

        assertNotNull(response);
        assertFalse(response.isBlank());

        System.out.println("LLM Response:");
        System.out.println(response);
    }
}
