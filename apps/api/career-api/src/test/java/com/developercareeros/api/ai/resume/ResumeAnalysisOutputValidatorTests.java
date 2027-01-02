package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import com.developercareeros.api.ai.resume.model.ResumeExtractionResult;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;
import org.junit.jupiter.api.Test;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ResumeAnalysisOutputValidatorTests {

    private final ResumeAnalysisOutputValidator validator = new ResumeAnalysisOutputValidator();

    @Test
    void rejectsNullResults() {
        assertInvalid(() -> validator.validate((ResumeExtractionResult) null), "extraction result");
        assertInvalid(() -> validator.validate((ResumeEvaluationResult) null), "evaluation result");
        assertInvalid(() -> validator.validate((ResumeFeedbackResult) null), "feedback result");
    }

    @Test
    void rejectsNullAndBlankExtractionValues() {
        ResumeExtractionResult nullSkill = mock(ResumeExtractionResult.class);
        when(nullSkill.skills()).thenReturn(Arrays.asList("Java", null));
        assertInvalid(() -> validator.validate(nullSkill), "skills[1]");

        assertInvalid(() -> validator.validate(extraction(
                List.of(" "),
                List.of(),
                List.of(),
                List.of(),
                List.of()
        )), "skills[0]");

        ResumeExtractionResult nullExperience = mock(ResumeExtractionResult.class);
        when(nullExperience.skills()).thenReturn(List.of());
        when(nullExperience.workExperience()).thenReturn(
                Arrays.asList((ResumeExtractionResult.WorkExperience) null)
        );
        assertInvalid(() -> validator.validate(nullExperience), "workExperience[0]");

        assertInvalid(() -> validator.validate(extraction(
                List.of(),
                List.of(),
                List.of(new ResumeExtractionResult.Project(null, " ", List.of())),
                List.of(),
                List.of()
        )), "projects[0]");

        assertInvalid(() -> validator.validate(extraction(
                List.of(),
                List.of(),
                List.of(),
                List.of(new ResumeExtractionResult.Education(null, " ", null)),
                List.of()
        )), "education[0]");

        assertInvalid(() -> validator.validate(extraction(
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(new ResumeExtractionResult.Certification(" ", null, null))
        )), "certifications[0].name");
    }

    @Test
    void rejectsNullAndInvalidEvaluationValues() {
        ResumeEvaluationResult nullStrength = mock(ResumeEvaluationResult.class);
        when(nullStrength.skillEvidence()).thenReturn(List.of());
        when(nullStrength.strengths()).thenReturn(Arrays.asList("Reliable", null));
        assertInvalid(() -> validator.validate(nullStrength), "strengths[1]");

        assertInvalid(() -> validator.validate(evaluation(List.of(
                new ResumeEvaluationResult.SkillEvidence(
                        " ", "Built Java services", ResumeEvaluationResult.EvidenceLevel.EXPLICIT
                )
        ))), "skillEvidence[0].skill");

        for (ResumeEvaluationResult.EvidenceLevel level : List.of(
                ResumeEvaluationResult.EvidenceLevel.EXPLICIT,
                ResumeEvaluationResult.EvidenceLevel.INDIRECT
        )) {
            assertInvalid(() -> validator.validate(evaluation(List.of(
                    new ResumeEvaluationResult.SkillEvidence("Java", " ", level)
            ))), "skillEvidence[0].evidence");
        }

        assertInvalid(() -> validator.validate(evaluation(List.of(
                new ResumeEvaluationResult.SkillEvidence("Java", "Built services", null)
        ))), "skillEvidence[0].evidenceLevel");

        ResumeEvaluationResult nullEvidenceEntry = mock(ResumeEvaluationResult.class);
        when(nullEvidenceEntry.skillEvidence()).thenReturn(
                Arrays.asList((ResumeEvaluationResult.SkillEvidence) null)
        );
        assertInvalid(() -> validator.validate(nullEvidenceEntry), "skillEvidence[0]");

        ResumeEvaluationResult notFound = evaluation(List.of(
                new ResumeEvaluationResult.SkillEvidence(
                        "Kubernetes", null, ResumeEvaluationResult.EvidenceLevel.NOT_FOUND
                )
        ));
        assertThat(validator.validate(notFound)).isSameAs(notFound);
    }

    @Test
    void rejectsNullAndInvalidFeedbackValues() {
        ResumeFeedbackResult nullRecommendation = mock(ResumeFeedbackResult.class);
        when(nullRecommendation.overallAssessment()).thenReturn("Relevant");
        when(nullRecommendation.recommendations()).thenReturn(
                Arrays.asList((ResumeFeedbackResult.FeedbackItem) null)
        );
        assertInvalid(() -> validator.validate(nullRecommendation), "recommendations[0]");

        assertInvalid(() -> validator.validate(new ResumeFeedbackResult(
                List.of(new ResumeFeedbackResult.FeedbackItem(
                        " ", "Unclear outcome", "Add supported detail", ResumeFeedbackResult.Priority.MEDIUM
                )),
                "Relevant"
        )), "recommendations[0].section");

        assertInvalid(() -> validator.validate(new ResumeFeedbackResult(
                List.of(new ResumeFeedbackResult.FeedbackItem(
                        "Experience", "Unclear outcome", "Add supported detail", null
                )),
                "Relevant"
        )), "recommendations[0].priority");

        assertInvalid(() -> validator.validate(new ResumeFeedbackResult(List.of(), " ")),
                "overallAssessment");
    }

    @Test
    void acceptsEmptyOptionalCollectionsAndFullyPopulatedResults() {
        ResumeExtractionResult emptyExtraction = extraction(
                List.of(), List.of(), List.of(), List.of(), List.of()
        );
        assertThat(validator.validate(emptyExtraction)).isSameAs(emptyExtraction);

        ResumeEvaluationResult emptyEvaluation = evaluation(List.of());
        assertThat(validator.validate(emptyEvaluation)).isSameAs(emptyEvaluation);

        ResumeFeedbackResult emptyFeedback = new ResumeFeedbackResult(
                List.of(), "No material changes needed."
        );
        assertThat(validator.validate(emptyFeedback)).isSameAs(emptyFeedback);

        ResumeExtractionResult populatedExtraction = new ResumeExtractionResult(
                "Backend engineer",
                List.of("Java"),
                List.of(new ResumeExtractionResult.WorkExperience(
                        "Example Co.", "Engineer", null, null, "Built services"
                )),
                List.of(new ResumeExtractionResult.Project("Platform", null, List.of("Spring"))),
                List.of(new ResumeExtractionResult.Education("Example University", "BSc", null)),
                List.of(new ResumeExtractionResult.Certification("Cloud certification", null, null))
        );
        assertThat(validator.validate(populatedExtraction)).isSameAs(populatedExtraction);

        ResumeEvaluationResult populatedEvaluation = new ResumeEvaluationResult(
                List.of(new ResumeEvaluationResult.SkillEvidence(
                        "Java", "Built backend services", ResumeEvaluationResult.EvidenceLevel.EXPLICIT
                )),
                List.of("Relevant experience"),
                List.of("Graduation date"),
                List.of("Clarify impact"),
                List.of("Date range is ambiguous")
        );
        assertThat(validator.validate(populatedEvaluation)).isSameAs(populatedEvaluation);

        ResumeFeedbackResult populatedFeedback = new ResumeFeedbackResult(
                List.of(new ResumeFeedbackResult.FeedbackItem(
                        "Experience",
                        "Impact is unclear",
                        "Add a substantiated outcome",
                        ResumeFeedbackResult.Priority.MEDIUM
                )),
                "The resume is relevant and can be clearer."
        );
        assertThat(validator.validate(populatedFeedback)).isSameAs(populatedFeedback);
    }

    private static ResumeExtractionResult extraction(
            List<String> skills,
            List<ResumeExtractionResult.WorkExperience> workExperience,
            List<ResumeExtractionResult.Project> projects,
            List<ResumeExtractionResult.Education> education,
            List<ResumeExtractionResult.Certification> certifications
    ) {
        return new ResumeExtractionResult(null, skills, workExperience, projects, education, certifications);
    }

    private static ResumeEvaluationResult evaluation(
            List<ResumeEvaluationResult.SkillEvidence> skillEvidence
    ) {
        return new ResumeEvaluationResult(skillEvidence, List.of(), List.of(), List.of(), List.of());
    }

    private static void assertInvalid(ThrowingCallable validation, String expectedMessage) {
        assertThatThrownBy(validation)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(expectedMessage);
    }
}
