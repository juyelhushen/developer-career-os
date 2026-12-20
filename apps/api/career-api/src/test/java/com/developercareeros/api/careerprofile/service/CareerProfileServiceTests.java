package com.developercareeros.api.careerprofile.service;

import com.developercareeros.api.TestCurrentUserConfiguration;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.careerprofile.dto.request.CareerPreferenceRequest;
import com.developercareeros.api.careerprofile.dto.request.CreateCareerProfileRequest;
import com.developercareeros.api.careerprofile.dto.request.EducationRequest;
import com.developercareeros.api.careerprofile.dto.request.ProfileSkillRequest;
import com.developercareeros.api.careerprofile.dto.request.ProjectRequest;
import com.developercareeros.api.careerprofile.dto.request.UpdateCareerProfileRequest;
import com.developercareeros.api.careerprofile.dto.request.WorkExperienceRequest;
import com.developercareeros.api.careerprofile.enums.EmploymentType;
import com.developercareeros.api.careerprofile.enums.ExperienceLevel;
import com.developercareeros.api.careerprofile.enums.ProficiencyLevel;
import com.developercareeros.api.careerprofile.enums.SkillCategory;
import com.developercareeros.api.careerprofile.enums.WorkMode;
import com.developercareeros.api.careerprofile.repository.CareerProfileRepository;
import com.developercareeros.api.careerprofile.repository.ProjectRepository;
import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({TestCurrentUserConfiguration.class, IdentityTestConfiguration.class})
@ActiveProfiles({"test", "dev"})
@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:career-profile-service;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class CareerProfileServiceTests {

    @Autowired
    private CareerProfileService careerProfileService;

    @Autowired
    private CareerProfileRepository careerProfileRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Test
    void createsProfileAndRejectsDuplicateForUser() {
        var userId = UUID.randomUUID();

        var created = careerProfileService.createProfile(userId, createProfileRequest());

        assertEquals(userId, careerProfileRepository.findById(created.id()).orElseThrow().getUserId());
        assertThrows(BusinessException.class, () ->
                careerProfileService.createProfile(userId, createProfileRequest()));
    }

    @Test
    void retrievesCompleteProfileAndReturnsNotFoundWhenMissing() {
        var userId = UUID.randomUUID();
        careerProfileService.createProfile(userId, createProfileRequest());

        var response = careerProfileService.getProfile(userId);

        assertEquals("Ada Lovelace", response.fullName());
        assertTrue(response.workExperiences().isEmpty());
        assertTrue(response.skills().isEmpty());
        assertTrue(response.educations().isEmpty());
        assertTrue(response.projects().isEmpty());
        assertEquals(null, response.careerPreferences());
        assertThrows(ResourceNotFoundException.class, () -> careerProfileService.getProfile(UUID.randomUUID()));
    }

    @Test
    void updatesEditableProfileFieldsWithoutChangingUserOwnership() {
        var userId = UUID.randomUUID();
        var profile = careerProfileService.createProfile(userId, createProfileRequest());

        var updated = careerProfileService.updateProfile(userId, new UpdateCareerProfileRequest(
                "Ada Byron", "ada.byron@example.com", "123", "Engineer", "Summary",
                "London", null, null, null
        ));

        assertEquals(profile.id(), updated.id());
        assertEquals("Ada Byron", updated.fullName());
        assertEquals(profile.id(), careerProfileService.getProfile(userId).id());
        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.updateProfile(UUID.randomUUID(), new UpdateCareerProfileRequest(
                        "Someone Else", "other@example.com", null, null, null, null, null, null, null
                )));
        assertEquals(userId, careerProfileRepository.findById(profile.id()).orElseThrow().getUserId());
    }

    @Test
    void workExperienceCanBeAddedUpdatedAndDeleted() {
        var userId = createProfile();
        var added = careerProfileService.addWorkExperience(userId, workExperienceRequest("Initial role"));

        var updated = careerProfileService.updateWorkExperience(
                userId, added.id(), workExperienceRequest("Updated role")
        );
        assertEquals("Updated role", updated.jobTitle());
        assertEquals(EmploymentType.FULL_TIME, updated.employmentType());

        careerProfileService.deleteWorkExperience(userId, added.id());
        assertTrue(careerProfileService.getProfile(userId).workExperiences().isEmpty());
    }

    @Test
    void experienceCannotBeModifiedThroughAnotherUsersProfile() {
        var ownerId = createProfile();
        var otherUserId = createProfile();
        var experience = careerProfileService.addWorkExperience(ownerId, workExperienceRequest("Engineer"));

        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.updateWorkExperience(
                        otherUserId, experience.id(), workExperienceRequest("Intruder")
                ));
        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.deleteWorkExperience(otherUserId, experience.id()));
    }

    @Test
    void allChildResourcesAreScopedToTheOwningUsersProfile() {
        var ownerId = createProfile();
        var otherUserId = createProfile();
        var skill = careerProfileService.addSkill(ownerId, skillRequest("Java", "5.00"));
        var education = careerProfileService.addEducation(ownerId, educationRequest("University", "BSc"));
        var project = careerProfileService.addProject(ownerId, projectRequest("Project", List.of("Java")));
        careerProfileService.createCareerPreference(ownerId, preferenceRequest(List.of("Engineer"), List.of("Remote")));

        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.updateSkill(otherUserId, skill.id(), skillRequest("Other", "2.00")));
        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.deleteSkill(otherUserId, skill.id()));
        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.updateEducation(otherUserId, education.id(), educationRequest("Elsewhere", "MSc")));
        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.deleteEducation(otherUserId, education.id()));
        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.updateProject(otherUserId, project.id(), projectRequest("Other", List.of())));
        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.deleteProject(otherUserId, project.id()));
        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.getCareerPreference(otherUserId));
        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.updateCareerPreference(otherUserId, preferenceRequest(null, null)));
    }

    @Test
    void skillsAreTrimmedNormalizedAndDuplicatesRejected() {
        var userId = createProfile();
        var skill = careerProfileService.addSkill(userId, skillRequest(" Java ", "12.50"));

        assertEquals("Java", skill.name());
        assertEquals(new BigDecimal("12.50"), skill.yearsOfExperience());
        var stored = jdbcTemplate.queryForObject(
                "select normalized_name from profile_skills where id = ?",
                String.class,
                skill.id()
        );
        assertEquals("java", stored);
        assertThrows(BusinessException.class, () ->
                careerProfileService.addSkill(userId, skillRequest("JAVA", "3.00")));

        var updated = careerProfileService.updateSkill(userId, skill.id(), skillRequest("Java 25", "13.00"));
        assertEquals("Java 25", updated.name());
        careerProfileService.deleteSkill(userId, skill.id());
        assertTrue(careerProfileService.getProfile(userId).skills().isEmpty());
    }

    @Test
    void educationCanBeAddedUpdatedAndDeleted() {
        var userId = createProfile();
        var education = careerProfileService.addEducation(userId, educationRequest("University", "BSc"));

        var updated = careerProfileService.updateEducation(
                userId, education.id(), educationRequest("New University", "MSc")
        );
        assertEquals("New University", updated.institution());
        assertEquals("MSc", updated.degree());

        careerProfileService.deleteEducation(userId, education.id());
        assertTrue(careerProfileService.getProfile(userId).educations().isEmpty());
    }

    @Test
    void projectTechnologyOwnershipIsCreatedUpdatedAndDeletedWithProject() {
        var userId = createProfile();
        var project = careerProfileService.addProject(userId, projectRequest("First", List.of(" Java ", "Spring")));

        assertEquals(List.of("Java", "Spring"), project.technologies());
        var updated = careerProfileService.updateProject(
                userId, project.id(), projectRequest("Updated", List.of(" Kotlin ", "Kotlin"))
        );
        assertEquals("Updated", updated.name());
        assertEquals(List.of("Kotlin"), updated.technologies());

        var technologyCount = jdbcTemplate.queryForObject(
                "select count(*) from project_technologies where project_id = ?",
                Long.class,
                project.id()
        );
        assertEquals(1L, technologyCount);

        careerProfileService.deleteProject(userId, project.id());
        assertFalse(projectRepository.findById(project.id()).isPresent());
        assertEquals(0L, jdbcTemplate.queryForObject(
                "select count(*) from project_technologies where project_id = ?",
                Long.class,
                project.id()
        ));
    }

    @Test
    void projectTechnologyChangesRollBackWithInvalidProjectUpdate() {
        var userId = createProfile();
        var project = careerProfileService.addProject(userId, projectRequest("Original", List.of("Java")));
        var invalidUpdate = projectRequest("Changed", List.of(" "));

        assertThrows(BusinessException.class, () ->
                careerProfileService.updateProject(userId, project.id(), invalidUpdate));

        var reloaded = careerProfileService.getProfile(userId).projects().getFirst();
        assertEquals("Original", reloaded.name());
        assertEquals(List.of("Java"), reloaded.technologies());
    }

    @Test
    void careerPreferenceCanBeCreatedRetrievedAndUpdatedWithDeduplicatedLists() {
        var userId = createProfile();
        var created = careerProfileService.createCareerPreference(
                userId,
                preferenceRequest(List.of("Engineer", " engineer ", "Lead"), List.of("Remote", " remote "))
        );

        assertEquals(List.of("Engineer", "Lead"), created.targetRoles());
        assertEquals(List.of("Remote"), created.preferredLocations());
        assertEquals(created.id(), careerProfileService.getCareerPreference(userId).id());
        assertThrows(BusinessException.class, () ->
                careerProfileService.createCareerPreference(userId, preferenceRequest(null, null)));

        var updated = careerProfileService.updateCareerPreference(
                userId,
                preferenceRequest(List.of("Architect"), List.of("Toronto"))
        );
        assertEquals(List.of("Architect"), updated.targetRoles());
        assertEquals(List.of("Toronto"), updated.preferredLocations());
        assertEquals(ExperienceLevel.SENIOR, updated.experienceLevel());
        assertEquals(WorkMode.REMOTE, updated.workMode());
        assertEquals(new BigDecimal("100000.00"), updated.minimumSalary());
    }

    @Test
    void profileReadMapsNestedChildrenAndDoesNotExposeUserId() {
        var userId = createProfile();
        careerProfileService.addWorkExperience(userId, workExperienceRequest("Engineer"));
        careerProfileService.addSkill(userId, skillRequest("Java", "5.00"));
        careerProfileService.addEducation(userId, educationRequest("University", "BSc"));
        careerProfileService.addProject(userId, projectRequest("Project", List.of("Java")));
        careerProfileService.createCareerPreference(userId, preferenceRequest(List.of("Engineer"), List.of("Remote")));

        var response = careerProfileService.getProfile(userId);

        assertEquals(1, response.workExperiences().size());
        assertEquals(1, response.skills().size());
        assertEquals(1, response.educations().size());
        assertEquals(List.of("Java"), response.projects().getFirst().technologies());
        assertEquals(List.of("Engineer"), response.careerPreferences().targetRoles());
        assertFalse(Arrays.stream(response.getClass().getRecordComponents())
                .anyMatch(component -> component.getName().equals("userId")));
    }

    @Test
    void missingChildResourceDoesNotLeakWhetherItExists() {
        var userId = createProfile();

        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.deleteEducation(userId, UUID.randomUUID()));
        assertThrows(ResourceNotFoundException.class, () ->
                careerProfileService.getCareerPreference(UUID.randomUUID()));
    }

    private UUID createProfile() {
        var userId = UUID.randomUUID();
        careerProfileService.createProfile(userId, createProfileRequest());
        return userId;
    }

    private CreateCareerProfileRequest createProfileRequest() {
        return new CreateCareerProfileRequest(
                "Ada Lovelace", "ada@example.com", null, null, null, null, null, null, null
        );
    }

    private WorkExperienceRequest workExperienceRequest(String jobTitle) {
        return new WorkExperienceRequest(
                "Analytical Engines", jobTitle, EmploymentType.FULL_TIME, "London",
                LocalDate.of(2020, 1, 1), null, true, "Built analytical systems"
        );
    }

    private ProfileSkillRequest skillRequest(String name, String years) {
        return new ProfileSkillRequest(
                name,
                SkillCategory.PROGRAMMING_LANGUAGE,
                ProficiencyLevel.ADVANCED,
                years == null ? null : new BigDecimal(years)
        );
    }

    private EducationRequest educationRequest(String institution, String degree) {
        return new EducationRequest(
                institution, degree, "Mathematics", "London",
                LocalDate.of(2010, 1, 1), LocalDate.of(2013, 1, 1), "First", "Honours"
        );
    }

    private ProjectRequest projectRequest(String name, List<String> technologies) {
        return new ProjectRequest(
                name, "Project description", "Developer", null, null,
                LocalDate.of(2021, 1, 1), null, technologies
        );
    }

    private CareerPreferenceRequest preferenceRequest(List<String> roles, List<String> locations) {
        return new CareerPreferenceRequest(
                ExperienceLevel.SENIOR, WorkMode.REMOTE,
                new BigDecimal("100000.00"), new BigDecimal("180000.00"),
                "INR", 30, roles, locations
        );
    }
}
