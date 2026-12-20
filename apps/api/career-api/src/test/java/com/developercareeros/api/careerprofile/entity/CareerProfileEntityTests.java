package com.developercareeros.api.careerprofile.entity;

import com.developercareeros.api.TestCurrentUserConfiguration;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.careerprofile.enums.EmploymentType;
import com.developercareeros.api.careerprofile.enums.ExperienceLevel;
import com.developercareeros.api.careerprofile.enums.ProficiencyLevel;
import com.developercareeros.api.careerprofile.enums.SkillCategory;
import com.developercareeros.api.careerprofile.enums.WorkMode;
import com.developercareeros.api.careerprofile.repository.CareerPreferenceRepository;
import com.developercareeros.api.careerprofile.repository.CareerProfileRepository;
import com.developercareeros.api.careerprofile.repository.EducationRepository;
import com.developercareeros.api.careerprofile.repository.ProfileSkillRepository;
import com.developercareeros.api.careerprofile.repository.ProjectRepository;
import com.developercareeros.api.careerprofile.repository.WorkExperienceRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({TestCurrentUserConfiguration.class, IdentityTestConfiguration.class})
@ActiveProfiles({"test", "dev"})
@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:career-profile-entities;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@Transactional
class CareerProfileEntityTests {

    @Autowired
    private CareerProfileRepository careerProfileRepository;

    @Autowired
    private WorkExperienceRepository workExperienceRepository;

    @Autowired
    private ProfileSkillRepository profileSkillRepository;

    @Autowired
    private EducationRepository educationRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private CareerPreferenceRepository careerPreferenceRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void persistsCareerProfileAggregateWithUuidEnumsDecimalsAndAuditFields() {
        var profile = new CareerProfile(UUID.randomUUID(), "Ada Lovelace", "ada@example.com");
        var workExperience = new WorkExperience(profile, "Analytical Engines", "Engineer",
                LocalDate.of(2020, 1, 1));
        workExperience.setEmploymentType(EmploymentType.FULL_TIME);
        profile.addWorkExperience(workExperience);

        var skill = new ProfileSkill(
                profile, "Java", "java", SkillCategory.PROGRAMMING_LANGUAGE, ProficiencyLevel.EXPERT
        );
        skill.setYearsOfExperience(new BigDecimal("12.50"));
        profile.addSkill(skill);

        var education = new Education(profile, "University", "Mathematics");
        profile.addEducation(education);

        var project = new Project(profile, "Career OS", "Career development platform");
        project.addTechnology(new ProjectTechnology(project, "Java"));
        profile.addProject(project);

        var preference = new CareerPreference(profile);
        preference.setExperienceLevel(ExperienceLevel.SENIOR);
        preference.setWorkMode(WorkMode.REMOTE);
        preference.setMinimumSalary(new BigDecimal("120000.00"));
        preference.setMaximumSalary(new BigDecimal("180000.00"));
        preference.addPreferredRole(new PreferenceRole(preference, "Senior Engineer"));
        preference.addPreferredLocation(new PreferenceLocation(preference, "Remote"));
        profile.setCareerPreference(preference);

        careerProfileRepository.saveAndFlush(profile);

        assertNotNull(profile.getId());
        assertNotNull(profile.getCreatedAt());
        assertNotNull(profile.getUpdatedAt());

        entityManager.clear();

        var loadedProfile = careerProfileRepository.findByUserId(profile.getUserId()).orElseThrow();
        assertTrue(careerProfileRepository.existsByUserId(profile.getUserId()));
        assertEquals(1, workExperienceRepository.findAllByCareerProfileId(loadedProfile.getId()).size());
        assertEquals(EmploymentType.FULL_TIME,
                workExperienceRepository.findAllByCareerProfileId(loadedProfile.getId()).getFirst()
                        .getEmploymentType());
        assertEquals(new BigDecimal("12.50"),
                profileSkillRepository.findAllByCareerProfileId(loadedProfile.getId()).getFirst()
                        .getYearsOfExperience());
        assertEquals(SkillCategory.PROGRAMMING_LANGUAGE,
                profileSkillRepository.findAllByCareerProfileId(loadedProfile.getId()).getFirst().getCategory());
        assertEquals(1, educationRepository.findAllByCareerProfileId(loadedProfile.getId()).size());
        assertEquals(1, projectRepository.findAllByCareerProfileId(loadedProfile.getId()).size());

        var loadedPreference = careerPreferenceRepository.findByCareerProfileId(loadedProfile.getId()).orElseThrow();
        assertEquals(ExperienceLevel.SENIOR, loadedPreference.getExperienceLevel());
        assertEquals(WorkMode.REMOTE, loadedPreference.getWorkMode());
        assertEquals(new BigDecimal("120000.00"), loadedPreference.getMinimumSalary());
        assertEquals(1, loadedPreference.getPreferredRoles().size());
        assertEquals(1, loadedPreference.getPreferredLocations().size());
        assertEquals(1, loadedProfile.getProjects().getFirst().getTechnologies().size());
    }

    @Test
    void userIdMustBeUnique() {
        var userId = UUID.randomUUID();
        careerProfileRepository.saveAndFlush(new CareerProfile(userId, "First", "first@example.com"));

        assertThrows(DataIntegrityViolationException.class, () ->
                careerProfileRepository.saveAndFlush(new CareerProfile(userId, "Second", "second@example.com")));
    }

    @Test
    void auditingUpdatesUpdatedAtWhenEntityChanges() throws InterruptedException {
        var profile = careerProfileRepository.saveAndFlush(
                new CareerProfile(UUID.randomUUID(), "Before", "before@example.com")
        );
        Instant originalUpdatedAt = profile.getUpdatedAt();

        Thread.sleep(5);
        profile.setFullName("After");
        careerProfileRepository.flush();

        assertNotEquals(originalUpdatedAt, profile.getUpdatedAt());
    }

    @Test
    void deletingProfileCascadesToAggregateOwnedRecords() {
        var profile = new CareerProfile(UUID.randomUUID(), "Cascade", "cascade@example.com");
        profile.addWorkExperience(new WorkExperience(profile, "Company", "Engineer", LocalDate.now()));
        profile.addSkill(new ProfileSkill(
                profile, "Java", "java", SkillCategory.PROGRAMMING_LANGUAGE, ProficiencyLevel.ADVANCED
        ));
        var project = new Project(profile, "Project", "Description");
        project.addTechnology(new ProjectTechnology(project, "Java"));
        profile.addProject(project);
        var preference = new CareerPreference(profile);
        preference.addPreferredRole(new PreferenceRole(preference, "Engineer"));
        preference.addPreferredLocation(new PreferenceLocation(preference, "Remote"));
        profile.setCareerPreference(preference);

        careerProfileRepository.saveAndFlush(profile);
        UUID profileId = profile.getId();

        careerProfileRepository.delete(profile);
        careerProfileRepository.flush();

        assertEquals(0, workExperienceRepository.findAllByCareerProfileId(profileId).size());
        assertEquals(0, profileSkillRepository.findAllByCareerProfileId(profileId).size());
        assertEquals(0, educationRepository.findAllByCareerProfileId(profileId).size());
        assertEquals(0, projectRepository.findAllByCareerProfileId(profileId).size());
        assertTrue(careerPreferenceRepository.findByCareerProfileId(profileId).isEmpty());
        assertEquals(0, entityManager.createQuery("select count(t) from ProjectTechnology t", Long.class)
                .getSingleResult());
        assertEquals(0, entityManager.createQuery("select count(r) from PreferenceRole r", Long.class)
                .getSingleResult());
        assertEquals(0, entityManager.createQuery("select count(l) from PreferenceLocation l", Long.class)
                .getSingleResult());
    }
}
