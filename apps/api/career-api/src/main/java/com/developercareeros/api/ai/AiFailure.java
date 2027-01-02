package com.developercareeros.api.ai;

import java.io.Serializable;

public record AiFailure(
        AiFailureCategory category,
        String stageName,
        String errorCode,
        String safeDescription
) implements Serializable {
    public AiFailure {
        if (category == null || stageName == null || stageName.isBlank()
                || errorCode == null || errorCode.isBlank()
                || safeDescription == null || safeDescription.isBlank()) {
            throw new IllegalArgumentException("AI failure details are incomplete");
        }
    }

    public static AiFailure create(AiFailureCategory category, String stageName) {
        return new AiFailure(
                category,
                stageName,
                errorCode(category),
                safeDescription(category)
        );
    }

    private static String errorCode(AiFailureCategory category) {
        return switch (category) {
            case PROVIDER_UNAVAILABLE -> "AI_PROVIDER_UNAVAILABLE";
            case PROVIDER_TIMEOUT -> "AI_PROVIDER_TIMEOUT";
            case PROVIDER_ERROR -> "AI_PROVIDER_ERROR";
            case STRUCTURED_OUTPUT_ERROR -> "AI_STRUCTURED_OUTPUT_INVALID";
            case OUTPUT_VALIDATION_ERROR -> "AI_OUTPUT_VALIDATION_FAILED";
            case EVIDENCE_VALIDATION_ERROR -> "AI_EVIDENCE_VALIDATION_FAILED";
            case WORKFLOW_ERROR -> "AI_WORKFLOW_FAILED";
        };
    }

    private static String safeDescription(AiFailureCategory category) {
        return switch (category) {
            case PROVIDER_UNAVAILABLE -> "The AI provider is unavailable.";
            case PROVIDER_TIMEOUT -> "The AI provider request timed out.";
            case PROVIDER_ERROR -> "The AI provider request failed.";
            case STRUCTURED_OUTPUT_ERROR -> "The AI response could not be parsed in the required format.";
            case OUTPUT_VALIDATION_ERROR -> "The AI response did not satisfy output validation.";
            case EVIDENCE_VALIDATION_ERROR -> "The AI response did not satisfy evidence validation.";
            case WORKFLOW_ERROR -> "The AI workflow failed unexpectedly.";
        };
    }
}
