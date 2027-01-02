package com.developercareeros.api.ai;

import tools.jackson.core.JacksonException;

import java.util.function.Supplier;

public final class AiProviderCall {

    private AiProviderCall() {
    }

    public static String content(Supplier<String> providerCall) {
        try {
            return providerCall.get();
        } catch (JacksonException exception) {
            throw AiFailureException.providerError(exception);
        }
    }
}
