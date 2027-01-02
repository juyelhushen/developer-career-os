package com.developercareeros.api.ai;

import org.springframework.ai.converter.StructuredOutputConverter;
import tools.jackson.core.JacksonException;

public final class AiStructuredOutput {

    private AiStructuredOutput() {
    }

    public static <T> T convert(String content, StructuredOutputConverter<T> converter) {
        if (content == null || content.isBlank()) {
            throw AiFailureException.structuredOutput(null);
        }
        try {
            return converter.convert(content);
        } catch (JacksonException exception) {
            throw AiFailureException.structuredOutput(exception);
        }
    }
}
