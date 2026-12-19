package com.developercareeros.api.careerprofile.mapper;

import com.developercareeros.api.careerprofile.dto.response.CareerPreferenceResponse;
import com.developercareeros.api.careerprofile.dto.response.CareerProfileResponse;
import com.developercareeros.api.careerprofile.dto.response.EducationResponse;
import com.developercareeros.api.careerprofile.dto.response.ProfileSkillResponse;
import com.developercareeros.api.careerprofile.dto.response.ProjectResponse;
import com.developercareeros.api.careerprofile.dto.response.WorkExperienceResponse;
import com.developercareeros.api.careerprofile.entity.CareerPreference;
import com.developercareeros.api.careerprofile.entity.CareerProfile;
import com.developercareeros.api.careerprofile.entity.Education;
import com.developercareeros.api.careerprofile.entity.ProfileSkill;
import com.developercareeros.api.careerprofile.entity.Project;
import com.developercareeros.api.careerprofile.entity.WorkExperience;
import org.springframework.stereotype.Component;

@Component
public class CareerProfileMapper {

    public CareerProfileResponse toResponse(CareerProfile profile) {
        return new CareerProfileResponse(
                profile.getId(),
                profile.getFullName(),
                profile.getEmail(),
                profile.getPhone(),
                profile.getHeadline(),
                profile.getSummary(),
                profile.getLocation(),
                profile.getLinkedinUrl(),
                profile.getGithubUrl(),
                profile.getPortfolioUrl(),
                profile.getWorkExperiences().stream().map(this::toResponse).toList(),
                profile.getSkills().stream().map(this::toResponse).toList(),
                profile.getEducations().stream().map(this::toResponse).toList(),
                profile.getProjects().stream().map(this::toResponse).toList(),
                profile.getCareerPreference() == null ? null : toResponse(profile.getCareerPreference()),
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }

    public WorkExperienceResponse toResponse(WorkExperience experience) {
        return new WorkExperienceResponse(
                experience.getId(),
                experience.getCompanyName(),
                experience.getJobTitle(),
                experience.getEmploymentType(),
                experience.getLocation(),
                experience.getStartDate(),
                experience.getEndDate(),
                experience.isCurrentlyWorking(),
                experience.getDescription(),
                experience.getCreatedAt(),
                experience.getUpdatedAt()
        );
    }

    public ProfileSkillResponse toResponse(ProfileSkill skill) {
        return new ProfileSkillResponse(
                skill.getId(),
                skill.getName(),
                skill.getCategory(),
                skill.getProficiency(),
                skill.getYearsOfExperience(),
                skill.getCreatedAt(),
                skill.getUpdatedAt()
        );
    }

    public EducationResponse toResponse(Education education) {
        return new EducationResponse(
                education.getId(),
                education.getInstitution(),
                education.getDegree(),
                education.getFieldOfStudy(),
                education.getLocation(),
                education.getStartDate(),
                education.getEndDate(),
                education.getGrade(),
                education.getGradeScale(),
                education.getCreatedAt(),
                education.getUpdatedAt()
        );
    }

    public ProjectResponse toResponse(Project project) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getRole(),
                project.getRepositoryUrl(),
                project.getProjectUrl(),
                project.getStartDate(),
                project.getEndDate(),
                project.getTechnologies().stream().map(technology -> technology.getTechnologyName()).toList(),
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }

    public CareerPreferenceResponse toResponse(CareerPreference preference) {
        return new CareerPreferenceResponse(
                preference.getId(),
                preference.getExperienceLevel(),
                preference.getWorkMode(),
                preference.getMinimumSalary(),
                preference.getMaximumSalary(),
                preference.getCurrency(),
                preference.getNoticePeriodDays(),
                preference.getPreferredRoles().stream().map(role -> role.getRole()).toList(),
                preference.getPreferredLocations().stream().map(location -> location.getLocation()).toList(),
                preference.getCreatedAt(),
                preference.getUpdatedAt()
        );
    }
}
