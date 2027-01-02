package com.developercareeros.api.ai.resume.model;

import java.util.List;

public record ResumeEvaluationDraft(
        List<SkillEvidence> skillEvidence,
        List<String> strengths,
        List<String> missingInformation,
        List<String> improvementAreas,
        List<String> factualWarnings
) {
    public record SkillEvidence(
            String skill,
            String evidenceQuote,
            ResumeEvaluationResult.EvidenceLevel evidenceLevel
    ) {}
}
