package com.developercareeros.api.ai.resume.model;

import java.io.Serializable;
import java.util.List;

public record ResumeEvaluationResult(
        List<SkillEvidence> skillEvidence,
        List<String> strengths,
        List<String> missingInformation,
        List<String> improvementAreas,
        List<String> factualWarnings
) implements Serializable {

    public ResumeEvaluationResult {
        skillEvidence = skillEvidence == null
                ? List.of() : List.copyOf(skillEvidence);
        strengths = strengths == null
                ? List.of() : List.copyOf(strengths);
        missingInformation = missingInformation == null
                ? List.of() : List.copyOf(missingInformation);
        improvementAreas = improvementAreas == null
                ? List.of() : List.copyOf(improvementAreas);
        factualWarnings = factualWarnings == null
                ? List.of() : List.copyOf(factualWarnings);
    }

    public record SkillEvidence(
            String skill,
            String evidence,
            EvidenceLevel evidenceLevel
    ) implements Serializable {
    }

    public enum EvidenceLevel {
        EXPLICIT,
        INDIRECT,
        NOT_FOUND
    }
}
