package com.developercareeros.api.ai.resume.model;

import java.util.List;

public record ResumeEvaluationDraft(
        List<Strength> strengths,
        List<String> missingInformation,
        List<String> improvementAreas,
        List<String> factualWarnings
) {
    public record SkillEvidence(
            String evidenceQuote,
            ResumeEvaluationResult.EvidenceLevel evidenceLevel
    ) {}

    public record Strength(
            String description,
            List<String> evidenceQuotes
    ) {}
}
