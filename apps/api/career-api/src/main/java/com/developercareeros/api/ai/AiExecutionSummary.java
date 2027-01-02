package com.developercareeros.api.ai;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

public record AiExecutionSummary(
        AiExecutionContext context,
        List<AiStageExecution> stages,
        Instant completedAt,
        long durationMillis,
        AiExecutionOutcome outcome,
        AiFailure failure
) implements java.io.Serializable {
    public AiExecutionSummary {
        if (context == null || completedAt == null || outcome == null) {
            throw new IllegalArgumentException("AI execution summary is incomplete");
        }
        if ((outcome == AiExecutionOutcome.FAILURE) != (failure != null)) {
            throw new IllegalArgumentException("AI execution failure does not match its outcome");
        }
        stages = stages == null ? List.of() : List.copyOf(stages);
        if (completedAt.isBefore(context.startedAt())) {
            throw new IllegalArgumentException("AI execution timestamps are invalid");
        }
        if (durationMillis < 0) {
            throw new IllegalArgumentException("AI execution duration must not be negative");
        }
    }

    public static AiExecutionSummary completed(
            AiExecutionContext context,
            List<AiStageExecution> stages,
            Instant completedAt,
            AiExecutionOutcome outcome,
            AiFailure failure
    ) {
        return new AiExecutionSummary(
                context,
                stages,
                completedAt,
                Duration.between(context.startedAt(), completedAt).toMillis(),
                outcome,
                failure
        );
    }

    public java.util.Optional<AiFailure> classifiedFailure() {
        return java.util.Optional.ofNullable(failure);
    }
}
