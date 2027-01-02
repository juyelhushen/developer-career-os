package com.developercareeros.api.ai;

public class AiFailureException extends IllegalArgumentException {
    private final AiFailureCategory category;
    private final String errorCode;

    private AiFailureException(
            AiFailureCategory category,
            String errorCode,
            String diagnosticMessage,
            Throwable cause
    ) {
        super(diagnosticMessage == null || diagnosticMessage.isBlank() ? errorCode : diagnosticMessage, cause);
        this.category = category;
        this.errorCode = errorCode;
    }

    public AiFailureCategory category() {
        return category;
    }

    public String errorCode() {
        return errorCode;
    }

    public static AiFailureException structuredOutput(Throwable cause) {
        return new AiFailureException(
                AiFailureCategory.STRUCTURED_OUTPUT_ERROR,
                "AI_STRUCTURED_OUTPUT_INVALID",
                "AI_STRUCTURED_OUTPUT_INVALID",
                cause
        );
    }

    public static AiFailureException outputValidation(Throwable cause) {
        return new AiFailureException(
                AiFailureCategory.OUTPUT_VALIDATION_ERROR,
                "AI_OUTPUT_VALIDATION_FAILED",
                diagnosticMessage(cause, "AI_OUTPUT_VALIDATION_FAILED"),
                cause
        );
    }

    public static AiFailureException evidenceValidation(Throwable cause) {
        return new AiFailureException(
                AiFailureCategory.EVIDENCE_VALIDATION_ERROR,
                "AI_EVIDENCE_VALIDATION_FAILED",
                diagnosticMessage(cause, "AI_EVIDENCE_VALIDATION_FAILED"),
                cause
        );
    }

    public static AiFailureException providerError(Throwable cause) {
        return new AiFailureException(
                AiFailureCategory.PROVIDER_ERROR,
                "AI_PROVIDER_ERROR",
                "AI_PROVIDER_ERROR",
                cause
        );
    }

    private static String diagnosticMessage(Throwable cause, String fallback) {
        return cause == null ? fallback : cause.getMessage();
    }
}
