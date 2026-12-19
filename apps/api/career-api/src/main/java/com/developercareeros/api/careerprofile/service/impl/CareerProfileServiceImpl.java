package com.developercareeros.api.careerprofile.service.impl;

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
import com.developercareeros.api.careerprofile.entity.CareerPreference;
import com.developercareeros.api.careerprofile.entity.CareerProfile;
import com.developercareeros.api.careerprofile.entity.Education;
import com.developercareeros.api.careerprofile.entity.PreferenceLocation;
import com.developercareeros.api.careerprofile.entity.PreferenceRole;
import com.developercareeros.api.careerprofile.entity.ProfileSkill;
import com.developercareeros.api.careerprofile.entity.Project;
import com.developercareeros.api.careerprofile.entity.ProjectTechnology;
import com.developercareeros.api.careerprofile.entity.WorkExperience;
import com.developercareeros.api.careerprofile.mapper.CareerProfileMapper;
import com.developercareeros.api.careerprofile.repository.CareerPreferenceRepository;
import com.developercareeros.api.careerprofile.repository.CareerProfileRepository;
import com.developercareeros.api.careerprofile.repository.EducationRepository;
import com.developercareeros.api.careerprofile.repository.ProfileSkillRepository;
import com.developercareeros.api.careerprofile.repository.ProjectRepository;
import com.developercareeros.api.careerprofile.repository.WorkExperienceRepository;
import com.developercareeros.api.careerprofile.service.CareerProfileService;
import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.common.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CareerProfileServiceImpl implements CareerProfileService {

    private final CareerProfileRepository careerProfileRepository;
    private final WorkExperienceRepository workExperienceRepository;
    private final ProfileSkillRepository profileSkillRepository;
    private final EducationRepository educationRepository;
    private final ProjectRepository projectRepository;
    private final CareerPreferenceRepository careerPreferenceRepository;
    private final CareerProfileMapper mapper;
    private final EntityManager entityManager;
    
    @Override
    @Transactional
    public CareerProfileResponse createProfile(UUID userId, CreateCareerProfileRequest request) {
        if (careerProfileRepository.existsByUserId(userId)) {
            throw new BusinessException("PROFILE_ALREADY_EXISTS", "A career profile already exists for this user.");
        }

        var profile = new CareerProfile(userId, request.fullName(), request.email());
        updateBasicFields(
                profile,
                request.phone(),
                request.headline(),
                request.summary(),
                request.location(),
                request.linkedinUrl(),
                request.githubUrl(),
                request.portfolioUrl()
        );
        careerProfileRepository.save(profile);
        entityManager.flush();
        return mapper.toResponse(profile);
    }

    @Override
    @Transactional(readOnly = true)
    public CareerProfileResponse getProfile(UUID userId) {
        return mapper.toResponse(requireProfile(userId));
    }

    @Override
    @Transactional
    public CareerProfileResponse updateProfile(UUID userId, UpdateCareerProfileRequest request) {
        var profile = requireProfile(userId);
        profile.setFullName(request.fullName());
        profile.setEmail(request.email());
        updateBasicFields(
                profile,
                request.phone(),
                request.headline(),
                request.summary(),
                request.location(),
                request.linkedinUrl(),
                request.githubUrl(),
                request.portfolioUrl()
        );
        entityManager.flush();
        return mapper.toResponse(profile);
    }

    @Override
    @Transactional
    public WorkExperienceResponse addWorkExperience(UUID userId, WorkExperienceRequest request) {
        var profile = requireProfile(userId);
        validateWorkExperienceDates(request);
        var experience = new WorkExperience(profile, request.companyName(), request.jobTitle(), request.startDate());
        applyWorkExperience(experience, request);
        profile.addWorkExperience(experience);
        entityManager.flush();
        return mapper.toResponse(experience);
    }

    @Override
    @Transactional
    public WorkExperienceResponse updateWorkExperience(
            UUID userId,
            UUID experienceId,
            WorkExperienceRequest request
    ) {
        var profile = requireProfile(userId);
        var experience = workExperienceRepository.findByIdAndCareerProfileId(experienceId, profile.getId())
                .orElseThrow(() -> childNotFound("Work experience"));
        validateWorkExperienceDates(request);
        applyWorkExperience(experience, request);
        entityManager.flush();
        return mapper.toResponse(experience);
    }

    @Override
    @Transactional
    public void deleteWorkExperience(UUID userId, UUID experienceId) {
        var profile = requireProfile(userId);
        var experience = workExperienceRepository.findByIdAndCareerProfileId(experienceId, profile.getId())
                .orElseThrow(() -> childNotFound("Work experience"));
        workExperienceRepository.delete(experience);
    }

    @Override
    @Transactional
    public ProfileSkillResponse addSkill(UUID userId, ProfileSkillRequest request) {
        var profile = requireProfile(userId);
        var name = requiredTrimmed(request.name(), "Skill name");
        var normalizedName = normalize(name);
        if (profileSkillRepository.existsByCareerProfileIdAndNormalizedName(profile.getId(), normalizedName)) {
            throw duplicateSkill();
        }

        var skill = new ProfileSkill(profile, name, normalizedName, request.category(), request.proficiency());
        skill.setYearsOfExperience(request.yearsOfExperience());
        profile.addSkill(skill);
        entityManager.flush();
        return mapper.toResponse(skill);
    }

    @Override
    @Transactional
    public ProfileSkillResponse updateSkill(UUID userId, UUID skillId, ProfileSkillRequest request) {
        var profile = requireProfile(userId);
        var skill = profileSkillRepository.findByIdAndCareerProfileId(skillId, profile.getId())
                .orElseThrow(() -> childNotFound("Profile skill"));
        var name = requiredTrimmed(request.name(), "Skill name");
        var normalizedName = normalize(name);
        if (profileSkillRepository.existsByCareerProfileIdAndNormalizedNameAndIdNot(
                profile.getId(), normalizedName, skill.getId()
        )) {
            throw duplicateSkill();
        }

        skill.setName(name);
        skill.setNormalizedName(normalizedName);
        skill.setCategory(request.category());
        skill.setProficiency(request.proficiency());
        skill.setYearsOfExperience(request.yearsOfExperience());
        entityManager.flush();
        return mapper.toResponse(skill);
    }

    @Override
    @Transactional
    public void deleteSkill(UUID userId, UUID skillId) {
        var profile = requireProfile(userId);
        var skill = profileSkillRepository.findByIdAndCareerProfileId(skillId, profile.getId())
                .orElseThrow(() -> childNotFound("Profile skill"));
        profileSkillRepository.delete(skill);
    }

    @Override
    @Transactional
    public EducationResponse addEducation(UUID userId, EducationRequest request) {
        var profile = requireProfile(userId);
        validateDateRange(request.startDate(), request.endDate(), "Education");
        var education = new Education(profile, request.institution(), request.degree());
        applyEducation(education, request);
        profile.addEducation(education);
        entityManager.flush();
        return mapper.toResponse(education);
    }

    @Override
    @Transactional
    public EducationResponse updateEducation(UUID userId, UUID educationId, EducationRequest request) {
        var profile = requireProfile(userId);
        var education = educationRepository.findByIdAndCareerProfileId(educationId, profile.getId())
                .orElseThrow(() -> childNotFound("Education"));
        validateDateRange(request.startDate(), request.endDate(), "Education");
        applyEducation(education, request);
        entityManager.flush();
        return mapper.toResponse(education);
    }

    @Override
    @Transactional
    public void deleteEducation(UUID userId, UUID educationId) {
        var profile = requireProfile(userId);
        var education = educationRepository.findByIdAndCareerProfileId(educationId, profile.getId())
                .orElseThrow(() -> childNotFound("Education"));
        educationRepository.delete(education);
    }

    @Override
    @Transactional
    public ProjectResponse addProject(UUID userId, ProjectRequest request) {
        var profile = requireProfile(userId);
        validateDateRange(request.startDate(), request.endDate(), "Project");
        var project = new Project(profile, request.name(), request.description());
        applyProject(project, request);
        profile.addProject(project);
        entityManager.flush();
        return mapper.toResponse(project);
    }

    @Override
    @Transactional
    public ProjectResponse updateProject(UUID userId, UUID projectId, ProjectRequest request) {
        var profile = requireProfile(userId);
        var project = projectRepository.findByIdAndCareerProfileId(projectId, profile.getId())
                .orElseThrow(() -> childNotFound("Project"));
        validateDateRange(request.startDate(), request.endDate(), "Project");
        applyProject(project, request);
        entityManager.flush();
        return mapper.toResponse(project);
    }

    @Override
    @Transactional
    public void deleteProject(UUID userId, UUID projectId) {
        var profile = requireProfile(userId);
        var project = projectRepository.findByIdAndCareerProfileId(projectId, profile.getId())
                .orElseThrow(() -> childNotFound("Project"));
        projectRepository.delete(project);
    }

    @Override
    @Transactional
    public CareerPreferenceResponse createCareerPreference(UUID userId, CareerPreferenceRequest request) {
        var profile = requireProfile(userId);
        if (careerPreferenceRepository.findByCareerProfileId(profile.getId()).isPresent()) {
            throw new BusinessException(
                    "CAREER_PREFERENCE_ALREADY_EXISTS",
                    "Career preferences already exist for this profile."
            );
        }
        validateSalaryRange(request);
        var preference = new CareerPreference(profile);
        applyCareerPreference(preference, request);
        careerPreferenceRepository.save(preference);
        entityManager.flush();
        return mapper.toResponse(preference);
    }

    @Override
    @Transactional(readOnly = true)
    public CareerPreferenceResponse getCareerPreference(UUID userId) {
        var profile = requireProfile(userId);
        var preference = careerPreferenceRepository.findByCareerProfileId(profile.getId())
                .orElseThrow(() -> childNotFound("Career preferences"));
        return mapper.toResponse(preference);
    }

    @Override
    @Transactional
    public CareerPreferenceResponse updateCareerPreference(UUID userId, CareerPreferenceRequest request) {
        var profile = requireProfile(userId);
        var preference = careerPreferenceRepository.findByCareerProfileId(profile.getId())
                .orElseThrow(() -> childNotFound("Career preferences"));
        validateSalaryRange(request);
        applyCareerPreference(preference, request);
        entityManager.flush();
        return mapper.toResponse(preference);
    }

    @Override
    @Transactional
    public CareerPreferenceResponse putCareerPreference(UUID userId, CareerPreferenceRequest request) {
        var profile = requireProfile(userId);
        validateSalaryRange(request);
        var preference = careerPreferenceRepository.findByCareerProfileId(profile.getId()).orElse(null);
        if (preference == null) {
            preference = new CareerPreference(profile);
            applyCareerPreference(preference, request);
            careerPreferenceRepository.save(preference);
        } else {
            applyCareerPreference(preference, request);
        }
        entityManager.flush();
        return mapper.toResponse(preference);
    }

    private CareerProfile requireProfile(UUID userId) {
        return careerProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Career profile was not found."));
    }

    private void updateBasicFields(
            CareerProfile profile,
            String phone,
            String headline,
            String summary,
            String location,
            String linkedinUrl,
            String githubUrl,
            String portfolioUrl
    ) {
        profile.setPhone(phone);
        profile.setHeadline(headline);
        profile.setSummary(summary);
        profile.setLocation(location);
        profile.setLinkedinUrl(linkedinUrl);
        profile.setGithubUrl(githubUrl);
        profile.setPortfolioUrl(portfolioUrl);
    }

    private void applyWorkExperience(WorkExperience experience, WorkExperienceRequest request) {
        experience.setCompanyName(request.companyName());
        experience.setJobTitle(request.jobTitle());
        experience.setEmploymentType(request.employmentType());
        experience.setLocation(request.location());
        experience.setStartDate(request.startDate());
        experience.setEndDate(request.endDate());
        experience.setCurrentlyWorking(request.currentlyWorking());
        experience.setDescription(request.description());
    }

    private void applyEducation(Education education, EducationRequest request) {
        education.setInstitution(request.institution());
        education.setDegree(request.degree());
        education.setFieldOfStudy(request.fieldOfStudy());
        education.setLocation(request.location());
        education.setStartDate(request.startDate());
        education.setEndDate(request.endDate());
        education.setGrade(request.grade());
        education.setGradeScale(request.gradeScale());
    }

    private void applyProject(Project project, ProjectRequest request) {
        project.setName(request.name());
        project.setDescription(request.description());
        project.setRole(request.role());
        project.setRepositoryUrl(request.repositoryUrl());
        project.setProjectUrl(request.projectUrl());
        project.setStartDate(request.startDate());
        project.setEndDate(request.endDate());

        project.getTechnologies().clear();
        normalizedUniqueValues(request.technologies(), "Project technology").forEach(
                technology -> project.addTechnology(new ProjectTechnology(project, technology))
        );
    }

    private void applyCareerPreference(CareerPreference preference, CareerPreferenceRequest request) {
        preference.setExperienceLevel(request.experienceLevel());
        preference.setWorkMode(request.workMode());
        preference.setMinimumSalary(request.minimumSalary());
        preference.setMaximumSalary(request.maximumSalary());
        preference.setCurrency(request.currency());
        preference.setNoticePeriodDays(request.noticePeriodDays());

        preference.getPreferredRoles().clear();
        normalizedUniqueValues(request.targetRoles(), "Target role").forEach(
                role -> preference.addPreferredRole(new PreferenceRole(preference, role))
        );

        preference.getPreferredLocations().clear();
        normalizedUniqueValues(request.preferredLocations(), "Preferred location").forEach(
                location -> preference.addPreferredLocation(new PreferenceLocation(preference, location))
        );
    }

    private void validateWorkExperienceDates(WorkExperienceRequest request) {
        validateDateRange(request.startDate(), request.endDate(), "Work experience");
        if (request.startDate().isAfter(LocalDate.now())) {
            throw new BusinessException("INVALID_EMPLOYMENT_DATES", "Work start date cannot be in the future.");
        }
        if (request.currentlyWorking() && request.endDate() != null) {
            throw new BusinessException(
                    "INVALID_EMPLOYMENT_DATES",
                    "Current employment cannot have an end date."
            );
        }
    }

    private void validateDateRange(LocalDate startDate, LocalDate endDate, String resourceName) {
        if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            throw new BusinessException(
                    "INVALID_DATE_RANGE",
                    "%s end date cannot precede its start date.".formatted(resourceName)
            );
        }
    }

    private void validateSalaryRange(CareerPreferenceRequest request) {
        if (request.minimumSalary() != null && request.minimumSalary().signum() < 0
                || request.maximumSalary() != null && request.maximumSalary().signum() < 0) {
            throw new BusinessException("INVALID_SALARY_RANGE", "Salary amounts cannot be negative.");
        }
        if (request.minimumSalary() != null && request.maximumSalary() != null
                && request.maximumSalary().compareTo(request.minimumSalary()) < 0) {
            throw new BusinessException(
                    "INVALID_SALARY_RANGE",
                    "Maximum salary must be greater than or equal to minimum salary."
            );
        }
    }

    private List<String> normalizedUniqueValues(List<String> values, String fieldName) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }

        Map<String, String> unique = new LinkedHashMap<>();
        for (String value : values) {
            var trimmed = requiredTrimmed(value, fieldName);
            unique.putIfAbsent(normalize(trimmed), trimmed);
        }
        return new ArrayList<>(unique.values());
    }

    private String requiredTrimmed(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new BusinessException("INVALID_PROFILE_VALUE", "%s cannot be blank.".formatted(fieldName));
        }
        return value.trim();
    }

    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private BusinessException duplicateSkill() {
        return new BusinessException("DUPLICATE_PROFILE_SKILL", "This skill already exists on the profile.");
    }

    private ResourceNotFoundException childNotFound(String resourceName) {
        return new ResourceNotFoundException("%s was not found for this career profile.".formatted(resourceName));
    }
}
