package com.developercareeros.api.ai;

import com.developercareeros.api.ai.config.AiModelIdentity;
import com.developercareeros.api.ai.config.AiModelProperties;
import com.developercareeros.api.ai.resume.ResumeAnalysisVersions;

import java.time.Instant;
import java.util.UUID;

public record AiExecutionContext(
        UUID executionId,
        AiModelProperties.Provider provider,
        AiModelIdentity modelIdentity,
        String workflowVersion,
        Instant startedAt
) implements java.io.Serializable {
    public static AiExecutionContext create(AiModelProperties properties, Instant startedAt) {
        return new AiExecutionContext(
                UUID.randomUUID(),
                properties.provider(),
                properties.identity(),
                ResumeAnalysisVersions.WORKFLOW_VERSION,
                startedAt
        );
    }
}
