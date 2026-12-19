package com.developercareeros.api.careerprofile.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CareerProfileResponse(
        UUID id,
        String fullName,
        String email,
        String phone,
        String headline,
        String summary,
        String location,
        String linkedinUrl,
        String githubUrl,
        String portfolioUrl,
        List<WorkExperienceResponse> workExperiences,
        List<ProfileSkillResponse> skills,
        List<EducationResponse> educations,
        List<ProjectResponse> projects,
        CareerPreferenceResponse careerPreferences,
        Instant createdAt,
        Instant updatedAt
) {

    public CareerProfileResponse {
        workExperiences = workExperiences == null ? List.of() : List.copyOf(workExperiences);
        skills = skills == null ? List.of() : List.copyOf(skills);
        educations = educations == null ? List.of() : List.copyOf(educations);
        projects = projects == null ? List.of() : List.copyOf(projects);
    }
}
