package com.developercareeros.api.ai.resume.model;

import com.developercareeros.api.ai.resume.EvidenceReference;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ResumeExtractionResult(
        String professionalSummary,
        List<String> skills,
        List<WorkExperience> workExperience,
        List<Project> projects,
        List<Education> education,
        List<Certification> certifications,
        Map<String, List<EvidenceReference>> skillEvidence
) implements Serializable {

    public ResumeExtractionResult {
        skills = skills == null ? List.of() : List.copyOf(skills);
        workExperience = workExperience == null
                ? List.of() : List.copyOf(workExperience);
        projects = projects == null ? List.of() : List.copyOf(projects);
        education = education == null ? List.of() : List.copyOf(education);
        certifications = certifications == null
                ? List.of() : List.copyOf(certifications);
        Map<String, List<EvidenceReference>> evidenceCopy = new LinkedHashMap<>();
        if (skillEvidence != null) {
            skillEvidence.forEach((skill, references) ->
                    evidenceCopy.put(skill, references == null ? List.of() : List.copyOf(references)));
        }
        skillEvidence = Map.copyOf(evidenceCopy);
    }

    public ResumeExtractionResult(
            String professionalSummary,
            List<String> skills,
            List<WorkExperience> workExperience,
            List<Project> projects,
            List<Education> education,
            List<Certification> certifications
    ) {
        this(professionalSummary, skills, workExperience, projects, education, certifications, Map.of());
    }

    public record WorkExperience(
            String company,
            String designation,
            String startDate,
            String endDate,
            String description,
            List<EvidenceReference> evidenceReferences
    ) implements Serializable {
        public WorkExperience {
            evidenceReferences = evidenceReferences == null ? List.of() : List.copyOf(evidenceReferences);
        }

        public WorkExperience(
                String company,
                String designation,
                String startDate,
                String endDate,
                String description
        ) {
            this(company, designation, startDate, endDate, description, List.of());
        }
    }

    public record Project(
            String name,
            String description,
            List<String> technologies,
            List<EvidenceReference> evidenceReferences
    ) implements Serializable {

        public Project {
            technologies = technologies == null
                    ? List.of() : List.copyOf(technologies);
            evidenceReferences = evidenceReferences == null
                    ? List.of() : List.copyOf(evidenceReferences);
        }

        public Project(String name, String description, List<String> technologies) {
            this(name, description, technologies, List.of());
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