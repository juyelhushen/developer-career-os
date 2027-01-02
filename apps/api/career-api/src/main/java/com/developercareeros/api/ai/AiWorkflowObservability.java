package com.developercareeros.api.ai;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Component
public class AiWorkflowObservability {

    private static final Logger logger = LoggerFactory.getLogger(AiWorkflowObservability.class);
    private static final String NONE = "none";
    private static final int MAX_MODEL_TAG_LENGTH = 64;

    private final MeterRegistry meterRegistry;

    public AiWorkflowObservability(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void executionStarted(AiExecutionContext context) {
        logger.info(
                "AI workflow started: executionId={}, provider={}, model={}, workflowVersion={}",
                context.executionId(),
                providerTag(context),
                safeModelTag(context),
                context.workflowVersion()
        );
    }

    public void record(AiExecutionSummary summary) {
        String provider = providerTag(summary.context());
        String outcome = outcomeTag(summary.outcome());

        Counter.builder("nextrole.ai.execution")
                .tag("provider", provider)
                .tag("outcome", outcome)
                .register(meterRegistry)
                .increment();
        Timer.builder("nextrole.ai.execution.duration")
                .tag("provider", provider)
                .tag("outcome", outcome)
                .register(meterRegistry)
                .record(summary.durationMillis(), TimeUnit.MILLISECONDS);

        for (AiStageExecution stage : summary.stages()) {
            recordStage(summary, provider, stage);
        }

        Optional<AiFailure> failure = summary.classifiedFailure();
        if (failure.isPresent()) {
            AiFailure details = failure.orElseThrow();
            logger.warn(
                    "AI workflow failed: executionId={}, provider={}, model={}, workflowVersion={}, "
                            + "durationMs={}, outcome={}, failureCategory={}, errorCode={}",
                    summary.context().executionId(),
                    provider,
                    safeModelTag(summary.context()),
                    summary.context().workflowVersion(),
                    summary.durationMillis(),
                    outcome,
                    categoryTag(details.category()),
                    details.errorCode()
            );
        } else {
            logger.info(
                    "AI workflow completed: executionId={}, provider={}, model={}, workflowVersion={}, "
                            + "durationMs={}, outcome={}",
                    summary.context().executionId(),
                    provider,
                    safeModelTag(summary.context()),
                    summary.context().workflowVersion(),
                    summary.durationMillis(),
                    outcome
            );
        }
    }

    private void recordStage(AiExecutionSummary summary, String provider, AiStageExecution stage) {
        String stageName = stageTag(stage.stageName());
        String outcome = outcomeTag(stage.outcome());
        String failureCategory = stage.outcome() == AiExecutionOutcome.SUCCESS
                ? NONE
                : summary.classifiedFailure()
                        .filter(failure -> failure.stageName().equals(stage.stageName()))
                        .map(AiFailure::category)
                        .map(AiWorkflowObservability::categoryTag)
                        .orElse(categoryTag(AiFailureCategory.WORKFLOW_ERROR));

        Counter.builder("nextrole.ai.stage.execution")
                .tag("provider", provider)
                .tag("stage", stageName)
                .tag("outcome", outcome)
                .tag("failure_category", failureCategory)
                .register(meterRegistry)
                .increment();
        Timer.builder("nextrole.ai.stage.duration")
                .tag("provider", provider)
                .tag("stage", stageName)
                .tag("outcome", outcome)
                .register(meterRegistry)
                .record(stage.durationMillis(), TimeUnit.MILLISECONDS);

        if (stage.outcome() == AiExecutionOutcome.FAILURE) {
            Optional<AiFailure> failure = summary.classifiedFailure()
                    .filter(details -> details.stageName().equals(stage.stageName()));
            AiFailure details = failure.orElse(null);
            logger.warn(
                    "AI stage failed: executionId={}, provider={}, model={}, workflowVersion={}, stage={}, "
                            + "durationMs={}, outcome={}, failureCategory={}, errorCode={}",
                    summary.context().executionId(),
                    provider,
                    safeModelTag(summary.context()),
                    summary.context().workflowVersion(),
                    stageName,
                    stage.durationMillis(),
                    outcome,
                    details == null ? AiFailureCategory.WORKFLOW_ERROR.name().toLowerCase(Locale.ROOT)
                            : categoryTag(details.category()),
                    details == null ? AiFailure.create(AiFailureCategory.WORKFLOW_ERROR, stageName).errorCode()
                            : details.errorCode()
            );
        } else {
            logger.info(
                    "AI stage completed: executionId={}, provider={}, model={}, workflowVersion={}, stage={}, "
                            + "durationMs={}, outcome={}",
                    summary.context().executionId(),
                    provider,
                    safeModelTag(summary.context()),
                    summary.context().workflowVersion(),
                    stageName,
                    stage.durationMillis(),
                    outcome
            );
        }
    }

    private static String providerTag(AiExecutionContext context) {
        return context.provider().name().toLowerCase(Locale.ROOT);
    }

    private static String outcomeTag(AiExecutionOutcome outcome) {
        return outcome.name().toLowerCase(Locale.ROOT);
    }

    private static String categoryTag(AiFailureCategory category) {
        return category.name().toLowerCase(Locale.ROOT);
    }

    private static String stageTag(String stage) {
        return switch (stage) {
            case "extraction", "evaluation", "feedback" -> stage;
            default -> "other";
        };
    }

    private static String safeModelTag(AiExecutionContext context) {
        String model = context.modelIdentity().configuredModelTag();
        if (model == null || model.isBlank()) {
            return "unknown";
        }
        StringBuilder safe = new StringBuilder(Math.min(model.length(), MAX_MODEL_TAG_LENGTH));
        model.codePoints()
                .filter(codePoint -> !Character.isISOControl(codePoint))
                .limit(MAX_MODEL_TAG_LENGTH)
                .forEach(safe::appendCodePoint);
        return safe.isEmpty() ? "unknown" : safe.toString();
    }
}
