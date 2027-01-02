package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import com.developercareeros.api.ai.resume.model.ResumeExtractionResult;
import com.developercareeros.api.ai.resume.model.ResumeEvaluationDraft;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;
import org.junit.jupiter.api.Test;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import tools.jackson.databind.json.JsonMapper;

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
        ResumeFeedbackResult nullRecommendation = new ResumeFeedbackResult(
                Arrays.asList((ResumeFeedbackResult.FeedbackItem) null),
                "Relevant"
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
    void rejectsFeedbackWithMissingCollectionsOrNestedFields() throws Exception {
        JsonMapper mapper = JsonMapper.builder().build();

        ResumeFeedbackResult missingRecommendations = mapper.readValue(
                """
                        {"overallAssessment":"Relevant"}
                        """,
                ResumeFeedbackResult.class
        );
        assertInvalid(
                () -> validator.validate(missingRecommendations),
                "recommendations must not be null"
        );

        ResumeFeedbackResult missingRecommendationFields = mapper.readValue(
                """
                        {
                          "recommendations":[{"section":"Experience"}],
                          "overallAssessment":"Relevant"
                        }
                        """,
                ResumeFeedbackResult.class
        );
        assertInvalid(
                () -> validator.validate(missingRecommendationFields),
                "recommendations[0].issue"
        );
    }

    @Test
    void rejectsUnknownStructuredOutputEnumValues() {
        JsonMapper mapper = JsonMapper.builder().build();

        assertThatThrownBy(() -> mapper.readValue(
                """
                        {"evidenceLevel":"UNSUPPORTED","evidenceQuote":"Built Java services"}
                        """,
                ResumeEvaluationDraft.SkillEvidence.class
        )).isInstanceOf(RuntimeException.class);

        assertThatThrownBy(() -> mapper.readValue(
                """
                        {
                          "recommendations":[
                            {"section":"Experience","issue":"Impact","recommendation":"Clarify impact","priority":"URGENT"}
                          ],
                          "overallAssessment":"Relevant"
                        }
                        """,
                ResumeFeedbackResult.class
        )).isInstanceOf(RuntimeException.class);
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

        String resume = "Backend engineer. Java. Built services. Platform delivered via Spring.";
        EvidenceReference javaReference = new ResumeEvidenceResolver().resolve(resume, "Java");
        EvidenceReference workReference = new ResumeEvidenceResolver().resolve(resume, "Built services.");
        EvidenceReference projectReference =
                new ResumeEvidenceResolver().resolve(resume, "Platform delivered via Spring.");
        ResumeExtractionResult populatedExtraction = new ResumeExtractionResult(
                "Backend engineer",
                List.of("Java"),
                List.of(new ResumeExtractionResult.WorkExperience(
                        "Example Co.", "Engineer", null, null, "Built services.",
                        List.of(workReference)
                )),
                List.of(new ResumeExtractionResult.Project(
                        "Platform", "Platform delivered via Spring.", List.of("Spring"),
                        List.of(projectReference)
                )),
                List.of(new ResumeExtractionResult.Education("Example University", "BSc", null)),
                List.of(new ResumeExtractionResult.Certification("Cloud certification", null, null)),
                java.util.Map.of("Java", List.of(javaReference))
        );
        assertThat(validator.validate(populatedExtraction, resume)).isSameAs(populatedExtraction);

        EvidenceReference evaluationReference =
                new ResumeEvidenceResolver().resolve(resume, "Built services.");
        ResumeEvaluationResult populatedEvaluation = new ResumeEvaluationResult(
                List.of(new ResumeEvaluationResult.SkillEvidence(
                        "Java", evaluationReference.quote(),
                        ResumeEvaluationResult.EvidenceLevel.EXPLICIT, List.of(evaluationReference)
                )),
                List.of("Relevant experience"),
                List.of("Graduation date"),
                List.of("Clarify impact"),
                List.of("Date range is ambiguous"),
                java.util.Map.of(
                        "Relevant experience",
                        List.of(new ResumeEvidenceResolver().resolve(resume, "Backend engineer."))
                )
        );
        assertThat(validator.validate(populatedEvaluation, resume)).isSameAs(populatedEvaluation);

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

    @Test
    void validatesVerifiedEvidenceAttachedToExtractedClaims() {
        String resume = "Used Java to build REST APIs. Delivered a reporting project.";
        EvidenceReference skillReference = new ResumeEvidenceResolver().resolve(resume, "Used Java");
        EvidenceReference experienceReference =
                new ResumeEvidenceResolver().resolve(resume, "build REST APIs");
        EvidenceReference projectReference =
                new ResumeEvidenceResolver().resolve(resume, "Delivered a reporting project.");
        ResumeExtractionResult result = new ResumeExtractionResult(
                null,
                List.of("Java"),
                List.of(new ResumeExtractionResult.WorkExperience(
                        "Example Co.", "Engineer", null, null, "Built REST APIs",
                        List.of(experienceReference)
                )),
                List.of(new ResumeExtractionResult.Project(
                        "Reporting", "Delivered reporting project", List.of(),
                        List.of(projectReference)
                )),
                List.of(),
                List.of(),
                java.util.Map.of("Java", List.of(skillReference))
        );

        assertThat(validator.validate(result, resume)).isSameAs(result);
        for (EvidenceReference reference : List.of(
                skillReference, experienceReference, projectReference
        )) {
            assertThat(resume.substring(reference.startOffset(), reference.endOffset()))
                    .isEqualTo(reference.quote());
        }
    }

    @Test
    void rejectsOutOfRangeAndMismatchedEvidenceOffsets() {
        String resume = "Used Java";
        EvidenceReference invalid = new EvidenceReference("Java", -1, 999);
        ResumeExtractionResult result = new ResumeExtractionResult(
                null, List.of("Java"), List.of(), List.of(), List.of(), List.of(),
                java.util.Map.of("Java", List.of(invalid))
        );

        assertInvalid(() -> validator.validate(result, resume), "invalid evidence offset");
    }

    @Test
    void requiresVerifiedReferencesForExplicitAndIndirectEvaluation() {
        String resume = "Built Java services";
        for (ResumeEvaluationResult.EvidenceLevel level : List.of(
                ResumeEvaluationResult.EvidenceLevel.EXPLICIT,
                ResumeEvaluationResult.EvidenceLevel.INDIRECT
        )) {
            ResumeEvaluationResult result = evaluation(List.of(
                    new ResumeEvaluationResult.SkillEvidence("Java", "Built Java services", level)
            ));
            assertInvalid(() -> validator.validate(result, resume), "verified evidence");
        }

        EvidenceReference reference = new ResumeEvidenceResolver().resolve(resume, "Built Java services");
        for (ResumeEvaluationResult.EvidenceLevel level : List.of(
                ResumeEvaluationResult.EvidenceLevel.EXPLICIT,
                ResumeEvaluationResult.EvidenceLevel.INDIRECT
        )) {
            ResumeEvaluationResult verified = new ResumeEvaluationResult(
                    List.of(new ResumeEvaluationResult.SkillEvidence(
                            "Java", reference.quote(), level, List.of(reference)
                    )),
                    List.of(), List.of("Add more context"), List.of(), List.of()
            );
            assertThat(validator.validate(verified, resume)).isSameAs(verified);
        }
    }

    @Test
    void acceptsNotFoundEvaluationWithoutEvidence() {
        ResumeEvaluationResult result = evaluation(List.of(
                new ResumeEvaluationResult.SkillEvidence(
                        "Kubernetes", null, ResumeEvaluationResult.EvidenceLevel.NOT_FOUND
                )
        ));

        assertThat(validator.validate(result, "Resume text")).isSameAs(result);
    }

    @Test
    void acceptsMatchingExtractedSkills() {
        ResumeExtractionResult extraction = extraction(
                List.of("Java", "Spring"), List.of(), List.of(), List.of(), List.of()
        );
        ResumeEvaluationResult evaluation = evaluation(List.of(
                notFoundSkill("Java"),
                notFoundSkill("Spring")
        ));

        assertThat(validator.validate(extraction, evaluation)).isSameAs(evaluation);
    }

    @Test
    void matchesSkillNamesCaseInsensitively() {
        ResumeExtractionResult extraction = extraction(
                List.of("Java"), List.of(), List.of(), List.of(), List.of()
        );
        ResumeEvaluationResult evaluation = evaluation(List.of(notFoundSkill("jAvA")));

        assertThat(validator.validate(extraction, evaluation)).isSameAs(evaluation);
    }

    @Test
    void matchesSkillsIgnoringLeadingTrailingAndRepeatedWhitespace() {
        ResumeExtractionResult extraction = extraction(
                List.of("  Spring\t  Boot  "), List.of(), List.of(), List.of(), List.of()
        );
        ResumeEvaluationResult evaluation = evaluation(List.of(notFoundSkill("Spring   Boot")));

        assertThat(validator.validate(extraction, evaluation)).isSameAs(evaluation);
        assertThat(extraction.skills()).containsExactly("  Spring\t  Boot  ");
        assertThat(evaluation.skillEvidence().getFirst().skill()).isEqualTo("Spring   Boot");
    }

    @Test
    void rejectsEvaluationSkillNotPresentInExtraction() {
        ResumeExtractionResult extraction = extraction(
                List.of("Java"), List.of(), List.of(), List.of(), List.of()
        );
        ResumeEvaluationResult evaluation = evaluation(List.of(notFoundSkill("Kubernetes")));

        assertInvalid(
                () -> validator.validate(extraction, evaluation),
                "skillEvidence[0].skill is not present in extracted skills"
        );
    }

    @Test
    void rejectsWhenAnyEvaluatedSkillIsNotExtracted() {
        ResumeExtractionResult extraction = extraction(
                List.of("Java", "Spring"), List.of(), List.of(), List.of(), List.of()
        );
        ResumeEvaluationResult evaluation = evaluation(List.of(
                notFoundSkill("Java"),
                notFoundSkill("Kubernetes")
        ));

        assertInvalid(
                () -> validator.validate(extraction, evaluation),
                "skillEvidence[1].skill is not present in extracted skills"
        );
    }

    @Test
    void acceptsEmptyExtractedAndEvaluatedSkillCollections() {
        ResumeExtractionResult extraction = extraction(
                List.of(), List.of(), List.of(), List.of(), List.of()
        );
        ResumeEvaluationResult evaluation = evaluation(List.of());

        assertThat(validator.validate(extraction, evaluation)).isSameAs(evaluation);
    }

    @Test
    void acceptsStrengthsWithVerifiedEvidence() {
        String resume = "Led a migration. Improved service reliability.";
        EvidenceReference reference = new ResumeEvidenceResolver().resolve(resume, "Led a migration.");
        ResumeEvaluationResult result = withStrengths(
                List.of("Led a successful migration"),
                java.util.Map.of("Led a successful migration", List.of(reference))
        );

        assertThat(validator.validate(result, resume)).isSameAs(result);
    }

    @Test
    void acceptsMultipleStrengthsWithTheirOwnEvidence() {
        String resume = "Led a migration. Improved service reliability.";
        ResumeEvaluationResult result = withStrengths(
                List.of("Led migration", "Improved reliability"),
                java.util.Map.of(
                        "Led migration",
                        List.of(new ResumeEvidenceResolver().resolve(resume, "Led a migration.")),
                        "Improved reliability",
                        List.of(new ResumeEvidenceResolver().resolve(resume, "Improved service reliability."))
                )
        );

        assertThat(validator.validate(result, resume)).isSameAs(result);
    }

    @Test
    void rejectsStrengthWithoutEvidence() {
        ResumeEvaluationResult result = withStrengths(
                List.of("Led a migration"),
                java.util.Map.of("Led a migration", List.of())
        );

        assertInvalid(() -> validator.validate(result, "Led a migration."), "strength must contain verified evidence");
    }

    @Test
    void rejectsStrengthEvidenceQuotationAbsentFromResume() {
        ResumeEvaluationResult result = withStrengths(
                List.of("Led a migration"),
                java.util.Map.of("Led a migration", List.of(new EvidenceReference("Led migration", 0, 13)))
        );

        assertInvalid(() -> validator.validate(result, "Led a migration."), "invalid evidence offset");
    }

    @Test
    void rejectsAmbiguousStrengthEvidenceQuotation() {
        String resume = "Led a migration. Led a migration.";
        ResumeEvaluationResult result = withStrengths(
                List.of("Led migration"),
                java.util.Map.of(
                        "Led migration",
                        List.of(new EvidenceReference("Led a migration.", 0, "Led a migration.".length()))
                )
        );

        assertInvalid(() -> validator.validate(result, resume), "ambiguous evidence quotation");
    }

    @Test
    void rejectsInvalidStrengthEvidenceOffsets() {
        ResumeEvaluationResult result = withStrengths(
                List.of("Led a migration"),
                java.util.Map.of(
                        "Led a migration",
                        List.of(new EvidenceReference("Led a migration.", -1, 15))
                )
        );

        assertInvalid(() -> validator.validate(result, "Led a migration."), "invalid evidence offset");
    }

    @Test
    void rejectsMalformedEvidenceReferences() {
        ResumeEvaluationResult blankQuote = withStrengths(
                List.of("Led migration"),
                java.util.Map.of(
                        "Led migration",
                        List.of(new EvidenceReference(" ", 0, 1))
                )
        );
        assertInvalid(
                () -> validator.validate(blankQuote, "Led a migration."),
                "evidence reference must contain a quotation"
        );

        ResumeEvaluationResult nullReference = mock(ResumeEvaluationResult.class);
        when(nullReference.skillEvidence()).thenReturn(List.of());
        when(nullReference.strengths()).thenReturn(List.of("Led migration"));
        when(nullReference.strengthEvidence()).thenReturn(
                java.util.Map.of("Led migration", Arrays.asList((EvidenceReference) null))
        );
        when(nullReference.missingInformation()).thenReturn(List.of());
        when(nullReference.improvementAreas()).thenReturn(List.of());
        when(nullReference.factualWarnings()).thenReturn(List.of());
        assertInvalid(
                () -> validator.validate(nullReference, "Led a migration."),
                "evidence reference must contain a quotation"
        );
    }

    @Test
    void exactQuoteDoesNotProveSemanticSupportForClaim() {
        String resume = "Built Java services.";
        EvidenceReference reference = new ResumeEvidenceResolver().resolve(resume, "Built Java services.");
        ResumeEvaluationResult result = withStrengths(
                List.of("Led a global team of 100 people"),
                java.util.Map.of(
                        "Led a global team of 100 people",
                        List.of(reference)
                )
        );

        assertThat(validator.validate(result, resume)).isSameAs(result);
    }

    @Test
    void acceptsMultipleClaimsSharingOneVerifiedQuotation() {
        String resume = "Built Java services.";
        EvidenceReference reference = new ResumeEvidenceResolver().resolve(resume, "Built Java services.");
        ResumeEvaluationResult result = withStrengths(
                List.of("Built services", "Worked with Java"),
                java.util.Map.of(
                        "Built services", List.of(reference),
                        "Worked with Java", List.of(reference)
                )
        );

        assertThat(validator.validate(result, resume)).isSameAs(result);
    }

    @Test
    void acceptsEmptyStrengthCollectionWithoutEvidence() {
        ResumeEvaluationResult result = withStrengths(List.of(), java.util.Map.of());

        assertThat(validator.validate(result, "Resume text")).isSameAs(result);
    }

    @Test
    void rejectsStrengthEvidenceForUnreturnedStrength() {
        String resume = "Led a migration. Improved service reliability.";
        ResumeEvaluationResult result = withStrengths(
                List.of("Led migration"),
                java.util.Map.of(
                        "Led migration",
                        List.of(new ResumeEvidenceResolver().resolve(resume, "Led a migration.")),
                        "Unreturned strength",
                        List.of(new ResumeEvidenceResolver().resolve(resume, "Improved service reliability."))
                )
        );

        assertInvalid(() -> validator.validate(result, resume), "strength evidence keys");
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

    private static ResumeEvaluationResult withStrengths(
            List<String> strengths,
            java.util.Map<String, List<EvidenceReference>> strengthEvidence
    ) {
        return new ResumeEvaluationResult(
                List.of(), strengths, List.of(), List.of(), List.of(), strengthEvidence
        );
    }

    private static ResumeEvaluationResult.SkillEvidence notFoundSkill(String skill) {
        return new ResumeEvaluationResult.SkillEvidence(
                skill, null, ResumeEvaluationResult.EvidenceLevel.NOT_FOUND
        );
    }

    private static void assertInvalid(ThrowingCallable validation, String expectedMessage) {
        assertThatThrownBy(validation)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(expectedMessage);
    }
}
