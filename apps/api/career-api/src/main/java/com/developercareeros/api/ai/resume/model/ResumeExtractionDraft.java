package com.developercareeros.api.ai.resume.model;

import java.util.List;

public record ResumeExtractionDraft(
        String professionalSummary,
        List<Skill> skills,
        List<WorkExperience> workExperience,
        List<Project> projects,
        List<ResumeExtractionResult.Education> education,
        List<ResumeExtractionResult.Certification> certifications
) {
    public record Skill(String name, List<String> evidenceQuotes) {}

    public record WorkExperience(
            String company,
            String designation,
            String startDate,
            String endDate,
            String description,
            List<String> evidenceQuotes
    ) {}

    public record Project(
            String name,
            String description,
            List<String> technologies,
            List<String> evidenceQuotes
    ) {}
}
