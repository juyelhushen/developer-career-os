package com.developercareeros.api.careerprofile.service;

import com.developercareeros.api.careerprofile.dto.request.CareerPreferenceRequest;
import com.developercareeros.api.careerprofile.dto.request.CreateCareerProfileRequest;
import com.developercareeros.api.careerprofile.dto.request.EducationRequest;
import com.developercareeros.api.careerprofile.dto.request.ProfileSkillRequest;
import com.developercareeros.api.careerprofile.dto.request.ProjectRequest;
import com.developercareeros.api.careerprofile.dto.request.UpdateCareerProfileRequest;
import com.developercareeros.api.careerprofile.dto.request.WorkExperienceRequest;
import com.developercareeros.api.careerprofile.dto.response.CareerPreferenceResponse;
import com.developercareeros.api.careerprofile.dto.response.CareerProfileResponse;
import com.developercareeros.api.careerprofile.dto.response.EducationResponse;
import com.developercareeros.api.careerprofile.dto.response.ProfileSkillResponse;
import com.developercareeros.api.careerprofile.dto.response.ProjectResponse;
import com.developercareeros.api.careerprofile.dto.response.WorkExperienceResponse;

import java.util.UUID;

public interface CareerProfileService {

    CareerProfileResponse createProfile(UUID userId, CreateCareerProfileRequest request);

    CareerProfileResponse getProfile(UUID userId);

    CareerProfileResponse updateProfile(UUID userId, UpdateCareerProfileRequest request);

    WorkExperienceResponse addWorkExperience(UUID userId, WorkExperienceRequest request);

    WorkExperienceResponse updateWorkExperience(UUID userId, UUID experienceId, WorkExperienceRequest request);

    void deleteWorkExperience(UUID userId, UUID experienceId);

    ProfileSkillResponse addSkill(UUID userId, ProfileSkillRequest request);

    ProfileSkillResponse updateSkill(UUID userId, UUID skillId, ProfileSkillRequest request);

    void deleteSkill(UUID userId, UUID skillId);

    EducationResponse addEducation(UUID userId, EducationRequest request);

    EducationResponse updateEducation(UUID userId, UUID educationId, EducationRequest request);

    void deleteEducation(UUID userId, UUID educationId);

    ProjectResponse addProject(UUID userId, ProjectRequest request);

    ProjectResponse updateProject(UUID userId, UUID projectId, ProjectRequest request);

    void deleteProject(UUID userId, UUID projectId);

    CareerPreferenceResponse createCareerPreference(UUID userId, CareerPreferenceRequest request);

    CareerPreferenceResponse getCareerPreference(UUID userId);

    CareerPreferenceResponse updateCareerPreference(UUID userId, CareerPreferenceRequest request);

    CareerPreferenceResponse putCareerPreference(UUID userId, CareerPreferenceRequest request);
}
