package com.developercareeros.api.careerprofile.dto;

import com.developercareeros.api.careerprofile.dto.request.CareerPreferenceRequest;
import com.developercareeros.api.careerprofile.dto.request.CreateCareerProfileRequest;
import com.developercareeros.api.careerprofile.dto.request.EducationRequest;
import com.developercareeros.api.careerprofile.dto.request.ProfileSkillRequest;
import com.developercareeros.api.careerprofile.dto.request.ProjectRequest;
import com.developercareeros.api.careerprofile.dto.request.WorkExperienceRequest;
import com.developercareeros.api.careerprofile.enums.EmploymentType;
import com.developercareeros.api.careerprofile.enums.ExperienceLevel;
import com.developercareeros.api.careerprofile.enums.ProficiencyLevel;
import com.developercareeros.api.careerprofile.enums.SkillCategory;
import com.developercareeros.api.careerprofile.enums.WorkMode;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CareerProfileDtoValidationTests {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        validatorFactory.close();
    }

    @Test
    void acceptsValidCreateProfileRequest() {
        var request = new CreateCareerProfileRequest(
                "Ada Lovelace", "ada@example.com", null, null, null, null,
                "https://linkedin.com/in/ada", null, " "
        );

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void rejectsMissingFullName() {
        var request = createRequest(" ", "ada@example.com", null, null);

        assertInvalid(request, "fullName");
    }

    @Test
    void rejectsInvalidEmail() {
        assertInvalid(createRequest("Ada", "not-an-email", null, null), "email");
    }

    @Test
    void rejectsExceededStringLength() {
        assertInvalid(createRequest("a".repeat(121), "ada@example.com", null, null), "fullName");
    }

    @Test
    void rejectsInvalidUrlButAcceptsBlankOptionalUrls() {
        assertInvalid(createRequest("Ada", "ada@example.com", "ftp://example.com", null), "linkedinUrl");
        assertTrue(validator.validate(createRequest("Ada", "ada@example.com", " ", null)).isEmpty());
    }

    @Test
    void rejectsWorkExperienceEndDateBeforeStartDate() {
        var request = workRequest(LocalDate.of(2022, 1, 1), LocalDate.of(2021, 12, 31), false);

        assertInvalid(request, null);
    }

    @Test
    void rejectsCurrentEmploymentWithEndDate() {
        var request = workRequest(LocalDate.of(2022, 1, 1), LocalDate.now(), true);

        assertInvalid(request, null);
    }

    @Test
    void rejectsSkillExperienceOutsideRange() {
        var request = new ProfileSkillRequest(
                "Java", SkillCategory.PROGRAMMING_LANGUAGE, ProficiencyLevel.ADVANCED, new BigDecimal("60.01")
        );

        assertInvalid(request, "yearsOfExperience");
    }

    @Test
    void rejectsEducationEndDateBeforeStartDate() {
        var request = new EducationRequest(
                "University", "Degree", null, null,
                LocalDate.of(2023, 1, 1), LocalDate.of(2022, 1, 1), null, null
        );

        assertInvalid(request, null);
    }

    @Test
    void rejectsProjectEndDateBeforeStartDate() {
        var request = new ProjectRequest(
                "Project", "Description", null, null, null,
                LocalDate.of(2023, 1, 1), LocalDate.of(2022, 1, 1), null
        );

        assertInvalid(request, null);
    }

    @Test
    void rejectsSalaryRangeWhereMaximumIsLessThanMinimum() {
        var request = preferenceRequest(
                new BigDecimal("100000"), new BigDecimal("99999"), "INR", 0, null, null
        );

        assertInvalid(request, null);
    }

    @Test
    void rejectsNegativeNoticePeriod() {
        var request = preferenceRequest(null, null, "INR", -1, null, null);

        assertInvalid(request, "noticePeriodDays");
    }

    @Test
    void rejectsBlankProjectTechnology() {
        var request = new ProjectRequest(
                "Project", "Description", null, null, null, null, null, List.of(" ")
        );

        assertInvalid(request, "technologies[0].<list element>");
    }

    @Test
    void rejectsProjectTechnologyLongerThanDatabaseColumnLimit() {
        var request = new ProjectRequest(
                "Project", "Description", null, null, null, null, null, List.of("t".repeat(81))
        );

        assertInvalid(request, "technologies[0].<list element>");
    }

    @Test
    void rejectsBlankAndNormalizedDuplicateRolesAndLocations() {
        var blank = preferenceRequest(null, null, "INR", null, List.of(" "), List.of(" "));
        var duplicate = preferenceRequest(null, null, "INR", null,
                List.of("Engineer", " engineer "), List.of("Remote", "REMOTE"));

        assertFalse(validator.validate(blank).isEmpty());
        assertFalse(validator.validate(duplicate).isEmpty());
    }

    @Test
    void defaultsCurrencyAndAllowsOptionalFieldsToBeOmitted() {
        var profile = createRequest("Ada", "ada@example.com", null, null);
        var preference = preferenceRequest(null, null, null, null, null, null);

        assertTrue(validator.validate(profile).isEmpty());
        assertTrue(validator.validate(preference).isEmpty());
        assertEquals("INR", preference.currency());
    }

    @Test
    void rejectsFutureWorkStartDate() {
        var request = workRequest(LocalDate.now().plusDays(1), null, false);

        assertInvalid(request, "startDate");
    }

    @Test
    void rejectsDuplicateProjectTechnologiesAfterNormalization() {
        var request = new ProjectRequest(
                "Project", "Description", null, null, null, null, null, List.of("Java", " java ")
        );

        assertInvalid(request, "technologies");
    }

    @Test
    void rejectsTargetRoleAndLocationListsOverMaximumSize() {
        var roles = Collections.nCopies(21, "Engineer");
        var locations = Collections.nCopies(21, "Remote");
        var request = preferenceRequest(null, null, "INR", null, roles, locations);

        assertFalse(validator.validate(request).isEmpty());
    }

    private static CreateCareerProfileRequest createRequest(
            String fullName,
            String email,
            String linkedinUrl,
            String githubUrl
    ) {
        return new CreateCareerProfileRequest(
                fullName, email, null, null, null, null, linkedinUrl, githubUrl, null
        );
    }

    private static WorkExperienceRequest workRequest(LocalDate startDate, LocalDate endDate, boolean current) {
        return new WorkExperienceRequest(
                "Company", "Engineer", EmploymentType.FULL_TIME, null, startDate, endDate, current, null
        );
    }

    private static CareerPreferenceRequest preferenceRequest(
            BigDecimal minimum,
            BigDecimal maximum,
            String currency,
            Integer noticePeriodDays,
            List<String> roles,
            List<String> locations
    ) {
        return new CareerPreferenceRequest(
                ExperienceLevel.SENIOR, WorkMode.REMOTE, minimum, maximum, currency, noticePeriodDays, roles, locations
        );
    }

    private static void assertInvalid(Object request, String expectedPropertyPath) {
        var violations = validator.validate(request);
        assertFalse(violations.isEmpty());
        if (expectedPropertyPath != null) {
            assertTrue(
                    violations.stream().anyMatch(violation ->
                            violation.getPropertyPath().toString().equals(expectedPropertyPath)),
                    () -> "Expected validation error on " + expectedPropertyPath + " but got " + violations
            );
        }
    }
}
