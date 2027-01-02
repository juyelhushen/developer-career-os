package com.developercareeros.api.ai.resume.nodes;

import com.developercareeros.api.ai.resume.ResumeAnalysisOutputValidator;
import com.developercareeros.api.ai.resume.ResumeEvidenceResolver;
import com.developercareeros.api.ai.resume.model.ResumeEvaluationDraft;
import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResumeEvaluationNodeEvidenceTests {

    private final ResumeEvidenceResolver resolver = new ResumeEvidenceResolver();
    private final ResumeAnalysisOutputValidator validator = new ResumeAnalysisOutputValidator();

    @Test
    void acceptsExplicitSkillWithVerifiedQuotation() {
        String resume = "Built Java services.";
        ResumeEvaluationResult result = resolve(
                resume, List.of("Java"),
                List.of(skill("Built Java services.", ResumeEvaluationResult.EvidenceLevel.EXPLICIT))
        );

        assertVerifiedEvidence(result, resume, ResumeEvaluationResult.EvidenceLevel.EXPLICIT);
    }

    @Test
    void acceptsIndirectSkillWithVerifiedQuotation() {
        String resume = "Designed distributed service boundaries.";
        ResumeEvaluationResult result = resolve(
                resume, List.of("Microservices"),
                List.of(skill(
                        "Designed distributed service boundaries.",
                        ResumeEvaluationResult.EvidenceLevel.INDIRECT
                ))
        );

        assertVerifiedEvidence(result, resume, ResumeEvaluationResult.EvidenceLevel.INDIRECT);
    }

    @Test
    void acceptsNotFoundSkillWithoutEvidence() {
        ResumeEvaluationResult result = resolve(
                "Resume text", List.of("Kubernetes"),
                List.of(skill(null, ResumeEvaluationResult.EvidenceLevel.NOT_FOUND))
        );

        assertThat(result.skillEvidence()).containsExactly(
                new ResumeEvaluationResult.SkillEvidence(
                        "Kubernetes", null, ResumeEvaluationResult.EvidenceLevel.NOT_FOUND, List.of()
                )
        );
        assertThat(validator.validate(result, "Resume text")).isSameAs(result);
    }

    @Test
    void rejectsNotFoundSkillWithSuppliedEvidence() {
        assertThatThrownBy(() -> resolve(
                "Used Kubernetes", List.of("Kubernetes"),
                List.of(skill("Used Kubernetes", ResumeEvaluationResult.EvidenceLevel.NOT_FOUND))
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("NOT_FOUND must not include a quotation");
    }

    @Test
    void draftDeserializationMapsOmittedEvidenceQuoteToNull() throws Exception {
        JsonMapper mapper = JsonMapper.builder().build();

        ResumeEvaluationDraft.SkillEvidence draft = mapper.readValue(
                """
                        {"evidenceLevel":"EXPLICIT"}
                        """,
                ResumeEvaluationDraft.SkillEvidence.class
        );

        assertThat(draft.evidenceQuote()).isNull();
    }

    @Test
    void rejectsExplicitAndIndirectSkillsWithMissingOrBlankEvidence() {
        for (ResumeEvaluationResult.EvidenceLevel level : List.of(
                ResumeEvaluationResult.EvidenceLevel.EXPLICIT,
                ResumeEvaluationResult.EvidenceLevel.INDIRECT
        )) {
            for (String quote : new String[]{null, "", "  "}) {
                assertThatThrownBy(() -> resolve(
                        "Built Java services", List.of("Java"), List.of(skill(quote, level))
                ))
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessageContaining("skillEvidence[0].evidence must not be blank");
            }
        }
    }

    @Test
    void resolvesMultipleSkillsWithMixedEvidenceLevelsInExtractedOrder() {
        String resume = "Built Java services and evaluated streaming data pipelines.";
        ResumeEvaluationResult result = resolve(
                resume,
                List.of("Java", "Data streaming", "Kubernetes"),
                List.of(
                        skill("Built Java services", ResumeEvaluationResult.EvidenceLevel.EXPLICIT),
                        skill("evaluated streaming data pipelines", ResumeEvaluationResult.EvidenceLevel.INDIRECT),
                        skill(null, ResumeEvaluationResult.EvidenceLevel.NOT_FOUND)
                )
        );

        assertThat(result.skillEvidence()).extracting(ResumeEvaluationResult.SkillEvidence::skill)
                .containsExactly("Java", "Data streaming", "Kubernetes");
        assertVerifiedEvidence(result, resume, ResumeEvaluationResult.EvidenceLevel.EXPLICIT, 0);
        assertVerifiedEvidence(result, resume, ResumeEvaluationResult.EvidenceLevel.INDIRECT, 1);
        assertThat(result.skillEvidence().get(2).evidenceReferences()).isEmpty();
        assertThat(validator.validate(result, resume)).isSameAs(result);
    }

    @Test
    void rejectsQuotationNotFoundInOriginalResume() {
        assertThatThrownBy(() -> resolve(
                "Used Kotlin", List.of("Java"),
                List.of(skill("Used Java", ResumeEvaluationResult.EvidenceLevel.EXPLICIT))
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("evidence quote was not found verbatim");
    }

    @Test
    void rejectsMissingOrExtraSkillResults() {
        assertThatThrownBy(() -> resolve(
                "Resume", List.of("Java", "Spring"),
                List.of(skill(null, ResumeEvaluationResult.EvidenceLevel.NOT_FOUND))
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must evaluate every extracted skill");
    }

    private ResumeEvaluationResult resolve(
            String resume,
            List<String> extractedSkills,
            List<ResumeEvaluationDraft.SkillEvidence> skillDrafts
    ) {
        return ResumeEvaluationNode.resolveEvidence(
                resume, extractedSkills, skillDrafts, summary(), resolver
        );
    }

    private void assertVerifiedEvidence(
            ResumeEvaluationResult result,
            String resume,
            ResumeEvaluationResult.EvidenceLevel expectedLevel
    ) {
        assertVerifiedEvidence(result, resume, expectedLevel, 0);
    }

    private void assertVerifiedEvidence(
            ResumeEvaluationResult result,
            String resume,
            ResumeEvaluationResult.EvidenceLevel expectedLevel,
            int index
    ) {
        ResumeEvaluationResult.SkillEvidence evidence = result.skillEvidence().get(index);
        assertThat(evidence.evidenceLevel()).isEqualTo(expectedLevel);
        assertThat(evidence.evidenceReferences()).isNotEmpty();
        evidence.evidenceReferences().forEach(reference ->
                assertThat(resume.substring(reference.startOffset(), reference.endOffset()))
                        .isEqualTo(reference.quote())
        );
        assertThat(validator.validate(result, resume)).isSameAs(result);
    }

    private static ResumeEvaluationDraft.SkillEvidence skill(
            String quote,
            ResumeEvaluationResult.EvidenceLevel level
    ) {
        return new ResumeEvaluationDraft.SkillEvidence(quote, level);
    }

    private static ResumeEvaluationDraft summary() {
        return new ResumeEvaluationDraft(List.of(), List.of(), List.of(), List.of());
    }
}
