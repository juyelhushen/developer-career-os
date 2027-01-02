package com.developercareeros.api.ai.resume.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.developercareeros.api.ai.resume.EvidenceReference;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ResumeEvaluationResult(
        List<SkillEvidence> skillEvidence,
        List<String> strengths,
        List<String> missingInformation,
        List<String> improvementAreas,
        List<String> factualWarnings,
        @JsonIgnore
        Map<String, List<EvidenceReference>> strengthEvidence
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
        Map<String, List<EvidenceReference>> evidenceCopy = new LinkedHashMap<>();
        if (strengthEvidence != null) {
            strengthEvidence.forEach((strength, references) ->
                    evidenceCopy.put(
                            strength,
                            references == null ? List.of() : List.copyOf(references)
                    ));
        }
        strengthEvidence = Map.copyOf(evidenceCopy);
    }

    public ResumeEvaluationResult(
            List<SkillEvidence> skillEvidence,
            List<String> strengths,
            List<String> missingInformation,
            List<String> improvementAreas,
            List<String> factualWarnings
    ) {
        this(skillEvidence, strengths, missingInformation, improvementAreas, factualWarnings, Map.of());
    }

    public record SkillEvidence(
            String skill,
            String evidence,
            EvidenceLevel evidenceLevel,
            List<EvidenceReference> evidenceReferences
    ) implements Serializable {
        public SkillEvidence {
            evidenceReferences = evidenceReferences == null ? List.of() : List.copyOf(evidenceReferences);
        }

        public SkillEvidence(String skill, String evidence, EvidenceLevel evidenceLevel) {
            this(skill, evidence, evidenceLevel, List.of());
        }
    }

    public enum EvidenceLevel {
        EXPLICIT,
        INDIRECT,
        NOT_FOUND
    }
}
