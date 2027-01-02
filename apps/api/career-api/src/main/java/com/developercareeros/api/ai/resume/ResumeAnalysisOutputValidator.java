package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.AiFailureException;
import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import com.developercareeros.api.ai.resume.model.ResumeExtractionResult;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

@Component
public class ResumeAnalysisOutputValidator {

    public ResumeExtractionResult validate(ResumeExtractionResult result) {
        validateExtractionStructure(result);
        if (!result.skills().isEmpty()
                || result.workExperience().stream().anyMatch(item -> hasText(item.description()))
                || result.projects().stream().anyMatch(item -> hasText(item.description()))
                || !result.skillEvidence().isEmpty()
                || result.workExperience().stream().anyMatch(item -> !item.evidenceReferences().isEmpty())
                || result.projects().stream().anyMatch(item -> !item.evidenceReferences().isEmpty())) {
            throw invalid("original resume text is required to verify extraction evidence");
        }
        return result;
    }

    private void validateExtractionStructure(ResumeExtractionResult result) {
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
    }

    public ResumeExtractionResult validate(ResumeExtractionResult result, String resumeText) {
        validateExtractionStructure(result);
        requireResumeText(resumeText);

        for (int i = 0; i < result.skills().size(); i++) {
            String skill = result.skills().get(i);
            List<EvidenceReference> references = result.skillEvidence().get(skill);
            if (references == null || references.isEmpty()) {
                throw invalid("skills[" + i + "] must contain verified evidence");
            }
            validateReferences(references, resumeText, "skills[" + i + "]");
        }
        for (int i = 0; i < result.workExperience().size(); i++) {
            ResumeExtractionResult.WorkExperience item = result.workExperience().get(i);
            if (hasText(item.description())) {
                validateRequiredReferences(
                        item.evidenceReferences(), resumeText, "workExperience[" + i + "]"
                );
            } else {
                validateReferences(item.evidenceReferences(), resumeText, "workExperience[" + i + "]");
            }
        }
        for (int i = 0; i < result.projects().size(); i++) {
            ResumeExtractionResult.Project item = result.projects().get(i);
            if (hasText(item.description())) {
                validateRequiredReferences(item.evidenceReferences(), resumeText, "projects[" + i + "]");
            } else {
                validateReferences(item.evidenceReferences(), resumeText, "projects[" + i + "]");
            }
        }
        for (var entry : result.skillEvidence().entrySet()) {
            if (!result.skills().contains(entry.getKey())) {
                throw invalid("skill evidence does not match an extracted skill");
            }
        }
        return result;
    }

    public ResumeEvaluationResult validate(ResumeEvaluationResult result) {
        validateEvaluationStructure(result);
        if (!result.strengths().isEmpty()) {
            throw invalid("original resume text is required to verify strength evidence");
        }
        for (int i = 0; i < result.skillEvidence().size(); i++) {
            ResumeEvaluationResult.SkillEvidence item = result.skillEvidence().get(i);
            if (item.evidenceLevel() != ResumeEvaluationResult.EvidenceLevel.NOT_FOUND) {
                throw invalid("original resume text is required to verify " +
                        "skillEvidence[" + i + "] references");
            }
            if (hasText(item.evidence()) || !item.evidenceReferences().isEmpty()) {
                throw invalid("NOT_FOUND evidence must not include a quotation");
            }
        }
        return result;
    }

    private void validateEvaluationStructure(ResumeEvaluationResult result) {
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
        if (result.strengthEvidence() == null) {
            throw invalid("strength evidence must not be null");
        }
        if (!result.strengthEvidence().keySet().equals(
                new java.util.HashSet<>(result.strengths())
        )) {
            throw invalid("strength evidence keys must match returned strengths");
        }
        for (String strength : result.strengths()) {
            List<EvidenceReference> references = result.strengthEvidence().get(strength);
            if (references == null || references.isEmpty()) {
                throw invalid("strength must contain verified evidence");
            }
        }
        validateStrings(result.missingInformation(), "missingInformation");
        validateStrings(result.improvementAreas(), "improvementAreas");
        validateStrings(result.factualWarnings(), "factualWarnings");
    }

    public ResumeEvaluationResult validate(ResumeEvaluationResult result, String resumeText) {
        validateEvaluationStructure(result);
        requireResumeText(resumeText);
        for (var entry : result.strengthEvidence().entrySet()) {
            validateRequiredReferences(entry.getValue(), resumeText, "strengthEvidence");
        }
        for (int i = 0; i < result.skillEvidence().size(); i++) {
            ResumeEvaluationResult.SkillEvidence item = result.skillEvidence().get(i);
            String path = "skillEvidence[" + i + "]";
            if (item.evidenceLevel() == ResumeEvaluationResult.EvidenceLevel.NOT_FOUND) {
                if (hasText(item.evidence()) || !item.evidenceReferences().isEmpty()) {
                    throw invalid(path + " NOT_FOUND evidence must not include a quotation");
                }
            } else {
                validateRequiredReferences(item.evidenceReferences(), resumeText, path);
                if (!item.evidence().equals(item.evidenceReferences().getFirst().quote())) {
                    throw invalid(path + " evidence must match its verified quotation");
                }
            }
        }
        return result;
    }

    public ResumeEvaluationResult validate(
            ResumeExtractionResult extraction,
            ResumeEvaluationResult evaluation
    ) {
        validateExtractionStructure(extraction);
        validateEvaluationStructure(evaluation);

        List<String> extractedSkills = extraction.skills().stream()
                .map(ResumeAnalysisOutputValidator::normalizeSkill)
                .toList();
        for (int i = 0; i < evaluation.skillEvidence().size(); i++) {
            String evaluatedSkill = normalizeSkill(evaluation.skillEvidence().get(i).skill());
            if (!extractedSkills.contains(evaluatedSkill)) {
                throw invalid("skillEvidence[" + i + "].skill is not present in extracted skills");
            }
        }
        return evaluation;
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

    private static void validateRequiredReferences(
            List<EvidenceReference> references,
            String resumeText,
            String path
    ) {
        if (references == null || references.isEmpty()) {
            throw invalid(path + " must contain verified evidence");
        }
        validateReferences(references, resumeText, path);
    }

    private static void validateReferences(
            List<EvidenceReference> references,
            String resumeText,
            String path
    ) {
        if (references == null) {
            throw invalid(path + " evidence references must not be null");
        }
        for (int i = 0; i < references.size(); i++) {
            EvidenceReference reference = references.get(i);
            if (reference == null || reference.quote() == null || reference.quote().isBlank()) {
                throw invalid(path + " evidence reference must contain a quotation");
            }
            int start = reference.startOffset();
            int end = reference.endOffset();
            if (start < 0 || end <= start || end > resumeText.length()
                    || resumeText.indexOf(reference.quote()) != start
                    || !resumeText.substring(start, end).equals(reference.quote())) {
                throw invalid(path + " contains an invalid evidence offset");
            }
            if (resumeText.indexOf(reference.quote(), start + 1) >= 0) {
                throw invalid(path + " contains an ambiguous evidence quotation");
            }
        }
    }

    private static void requireResumeText(String resumeText) {
        if (resumeText == null) {
            throw invalid("original resume text must not be null");
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String normalizeSkill(String skill) {
        StringBuilder normalized = new StringBuilder();
        boolean pendingSpace = false;
        for (int offset = 0; offset < skill.length();) {
            int codePoint = skill.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
                pendingSpace = !normalized.isEmpty();
            } else {
                if (pendingSpace) {
                    normalized.append(' ');
                    pendingSpace = false;
                }
                normalized.appendCodePoint(codePoint);
            }
        }
        return normalized.toString().toLowerCase(Locale.ROOT);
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
        return AiFailureException.outputValidation(
                new IllegalArgumentException("Invalid resume analysis output: " + detail)
        );
    }
}
