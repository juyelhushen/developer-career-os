package com.developercareeros.api.resume.dto;

import java.util.List;

public record ResumeStructuredContent(
        ResumePersonalDetails personal,
        String professionalSummary,
        List<String> skills,
        List<ResumeWorkExperience> workExperience,
        List<ResumeProject> projects,
        List<ResumeEducation> education,
        List<ResumeCertification> certifications
) {
    public ResumeStructuredContent {
        skills = skills == null ? List.of() : List.copyOf(skills);
        workExperience = workExperience == null ? List.of() : List.copyOf(workExperience);
        projects = projects == null ? List.of() : List.copyOf(projects);
        education = education == null ? List.of() : List.copyOf(education);
        certifications = certifications == null ? List.of() : List.copyOf(certifications);
    }
}
