package com.developercareeros.api.ai;

import java.time.Duration;
import java.time.Instant;

public record AiStageExecution(
        String stageName,
        String promptVersion,
        Instant startedAt,
        Instant completedAt,
        long durationMillis,
        AiExecutionOutcome outcome
) implements java.io.Serializable {
    public AiStageExecution {
        if (stageName == null || stageName.isBlank()) {
            throw new IllegalArgumentException("AI stage name is required");
        }
        if (promptVersion == null || promptVersion.isBlank()) {
            throw new IllegalArgumentException("AI prompt version is required");
        }
        if (startedAt == null || completedAt == null || completedAt.isBefore(startedAt)) {
            throw new IllegalArgumentException("AI stage timestamps are invalid");
        }
        if (outcome == null) {
            throw new IllegalArgumentException("AI stage outcome is required");
        }
        if (durationMillis < 0) {
            throw new IllegalArgumentException("AI stage duration must not be negative");
        }
    }

    public static AiStageExecution completed(
            String stageName,
            String promptVersion,
            Instant startedAt,
            Instant completedAt,
            AiExecutionOutcome outcome
    ) {
        return new AiStageExecution(
                stageName,
                promptVersion,
                startedAt,
                completedAt,
                Duration.between(startedAt, completedAt).toMillis(),
                outcome
        );
    }
}
