package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import com.developercareeros.api.ai.resume.model.ResumeExtractionResult;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ResumeAnalysisOutputValidator {

    public ResumeExtractionResult validate(ResumeExtractionResult result) {
        if (result == null) {
            throw invalid("extraction result must not be null");
        }

        validateStrings(result.skills(), "skills");
        validateEntries(result.workExperience(), "workExperience");
        for (int i = 0; i < result.workExperience().size(); i++) {
            ResumeExtractionResult.WorkExperience item = result.workExperience().get(i);
            requireAnyText(
                    "workExperience[" + i + "]",
                    item.company(),
                    item.designation(),
                    item.description()
            );
        }

        validateEntries(result.projects(), "projects");
        for (int i = 0; i < result.projects().size(); i++) {
            ResumeExtractionResult.Project item = result.projects().get(i);
            requireAnyText("projects[" + i + "]", item.name(), item.description());
            validateStrings(item.technologies(), "projects[" + i + "].technologies");
        }

        validateEntries(result.education(), "education");
        for (int i = 0; i < result.education().size(); i++) {
            ResumeExtractionResult.Education item = result.education().get(i);
            requireAnyText("education[" + i + "]", item.institution(), item.degree());
        }

        validateEntries(result.certifications(), "certifications");
        for (int i = 0; i < result.certifications().size(); i++) {
            requireText(
                    result.certifications().get(i).name(),
                    "certifications[" + i + "].name"
            );
        }
        return result;
    }

    public ResumeEvaluationResult validate(ResumeEvaluationResult result) {
        if (result == null) {
            throw invalid("evaluation result must not be null");
        }

        validateEntries(result.skillEvidence(), "skillEvidence");
        for (int i = 0; i < result.skillEvidence().size(); i++) {
            ResumeEvaluationResult.SkillEvidence item = result.skillEvidence().get(i);
            String path = "skillEvidence[" + i + "]";
            requireText(item.skill(), path + ".skill");
            if (item.evidenceLevel() == null) {
                throw invalid(path + ".evidenceLevel must not be null");
            }
            if (item.evidenceLevel() != ResumeEvaluationResult.EvidenceLevel.NOT_FOUND) {
                requireText(item.evidence(), path + ".evidence");
            }
        }

        validateStrings(result.strengths(), "strengths");
        validateStrings(result.missingInformation(), "missingInformation");
        validateStrings(result.improvementAreas(), "improvementAreas");
        validateStrings(result.factualWarnings(), "factualWarnings");
        return result;
    }

    public ResumeFeedbackResult validate(ResumeFeedbackResult result) {
        if (result == null) {
            throw invalid("feedback result must not be null");
        }

        requireText(result.overallAssessment(), "overallAssessment");
        validateEntries(result.recommendations(), "recommendations");
        for (int i = 0; i < result.recommendations().size(); i++) {
            ResumeFeedbackResult.FeedbackItem item = result.recommendations().get(i);
            String path = "recommendations[" + i + "]";
            requireText(item.section(), path + ".section");
            requireText(item.issue(), path + ".issue");
            requireText(item.recommendation(), path + ".recommendation");
            if (item.priority() == null) {
                throw invalid(path + ".priority must not be null");
            }
        }
        return result;
    }

    private static <T> void validateEntries(List<T> values, String path) {
        validateCollection(values, path);
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i) == null) {
                throw invalid(path + "[" + i + "] must not be null");
            }
        }
    }

    private static void validateStrings(List<String> values, String path) {
        validateCollection(values, path);
        for (int i = 0; i < values.size(); i++) {
            String value = values.get(i);
            if (value == null) {
                throw invalid(path + "[" + i + "] must not be null");
            }
            if (value.isBlank()) {
                throw invalid(path + "[" + i + "] must not be blank");
            }
        }
    }

    private static void validateCollection(List<?> values, String path) {
        if (values == null) {
            throw invalid(path + " must not be null");
        }
    }

    private static void requireText(String value, String path) {
        if (value == null || value.isBlank()) {
            throw invalid(path + " must not be blank");
        }
    }

    private static void requireAnyText(String path, String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return;
            }
        }
        throw invalid(path + " must contain at least one identifying field");
    }

    private static IllegalArgumentException invalid(String detail) {
        return new IllegalArgumentException("Invalid resume analysis output: " + detail);
    }
}
