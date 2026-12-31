package com.developercareeros.api.ai.resume.model;


import java.io.Serializable;
import java.util.List;

public record ResumeExtractionResult(
        String professionalSummary,
        List<String> skills,
        List<WorkExperience> workExperience,
        List<Project> projects,
        List<Education> education,
        List<Certification> certifications
) implements Serializable {

    public ResumeExtractionResult {
        skills = skills == null ? List.of() : List.copyOf(skills);
        workExperience = workExperience == null
                ? List.of() : List.copyOf(workExperience);
        projects = projects == null ? List.of() : List.copyOf(projects);
        education = education == null ? List.of() : List.copyOf(education);
        certifications = certifications == null
                ? List.of() : List.copyOf(certifications);
    }

    public record WorkExperience(
            String company,
            String designation,
            String startDate,
            String endDate,
            String description
    ) implements Serializable {}

    public record Project(
            String name,
            String description,
            List<String> technologies
    ) implements Serializable {

        public Project {
            technologies = technologies == null
                    ? List.of() : List.copyOf(technologies);
        }
    }

    public record Education(
            String institution,
            String degree,
            String graduationYear
    ) implements Serializable {}

    public record Certification(
            String name,
            String issuingOrganization,
            String issueDate
    ) implements Serializable {}
}