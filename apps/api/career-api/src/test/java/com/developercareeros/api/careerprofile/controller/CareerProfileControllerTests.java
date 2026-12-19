package com.developercareeros.api.careerprofile.controller;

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
import com.developercareeros.api.careerprofile.enums.EmploymentType;
import com.developercareeros.api.careerprofile.enums.ExperienceLevel;
import com.developercareeros.api.careerprofile.enums.ProficiencyLevel;
import com.developercareeros.api.careerprofile.enums.SkillCategory;
import com.developercareeros.api.careerprofile.enums.WorkMode;
import com.developercareeros.api.careerprofile.security.CurrentUserProvider;
import com.developercareeros.api.careerprofile.service.CareerProfileService;
import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.common.exception.GlobalExceptionHandler;
import com.developercareeros.api.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CareerProfileController.class)
@Import(GlobalExceptionHandler.class)
class CareerProfileControllerTests {

    private static final UUID USER_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID RESOURCE_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CareerProfileService careerProfileService;

    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    @Test
    void createsProfileUsingTrustedUserAndIgnoresClientOwnership() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(careerProfileService.createProfile(eq(USER_ID), any(CreateCareerProfileRequest.class)))
                .thenReturn(profileResponse());

        mockMvc.perform(post("/api/v1/career-profile")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId":"30000000-0000-0000-0000-000000000001",
                                  "fullName":"Ada Lovelace",
                                  "email":"ada@example.com"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(RESOURCE_ID.toString()))
                .andExpect(jsonPath("$.data.userId").doesNotExist());

        verify(currentUserProvider).getCurrentUserId();
        verify(careerProfileService).createProfile(eq(USER_ID), any(CreateCareerProfileRequest.class));
    }

    @Test
    void getsAndUpdatesCurrentProfile() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(careerProfileService.getProfile(USER_ID)).thenReturn(profileResponse());
        when(careerProfileService.updateProfile(eq(USER_ID), any(UpdateCareerProfileRequest.class)))
                .thenReturn(profileResponse());

        mockMvc.perform(get("/api/v1/career-profile")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Ada Lovelace"));

        mockMvc.perform(put("/api/v1/career-profile")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Ada Lovelace","email":"ada@example.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(careerProfileService).getProfile(USER_ID);
        verify(careerProfileService).updateProfile(eq(USER_ID), any(UpdateCareerProfileRequest.class));
    }

    @Test
    void mapsProfileNotFoundToStructured404() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(careerProfileService.getProfile(USER_ID)).thenThrow(new ResourceNotFoundException("Profile not found."));

        mockMvc.perform(get("/api/v1/career-profile")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void validatesRequestAndMapsBusinessConflicts() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(careerProfileService.createProfile(eq(USER_ID), any(CreateCareerProfileRequest.class)))
                .thenThrow(new BusinessException("PROFILE_ALREADY_EXISTS", "Profile already exists."));

        mockMvc.perform(post("/api/v1/career-profile")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"","email":"invalid"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors").isArray());

        mockMvc.perform(post("/api/v1/career-profile")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Ada","email":"ada@example.com"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PROFILE_ALREADY_EXISTS"));
    }

    @Test
    void createsUpdatesAndDeletesWorkExperienceWithRestStatuses() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(careerProfileService.addWorkExperience(eq(USER_ID), any(WorkExperienceRequest.class)))
                .thenReturn(workExperienceResponse());
        when(careerProfileService.updateWorkExperience(eq(USER_ID), eq(RESOURCE_ID), any(WorkExperienceRequest.class)))
                .thenReturn(workExperienceResponse());
        doNothing().when(careerProfileService).deleteWorkExperience(USER_ID, RESOURCE_ID);

        mockMvc.perform(post("/api/v1/career-profile/experiences")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workExperienceJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.companyName").value("Analytical Engines"));

        mockMvc.perform(put("/api/v1/career-profile/experiences/" + RESOURCE_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workExperienceJson()))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/career-profile/experiences/" + RESOURCE_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(careerProfileService).addWorkExperience(eq(USER_ID), any(WorkExperienceRequest.class));
        verify(careerProfileService).updateWorkExperience(eq(USER_ID), eq(RESOURCE_ID), any());
        verify(careerProfileService).deleteWorkExperience(USER_ID, RESOURCE_ID);
    }

    @Test
    void exposesSkillAndEducationCreateUpdateDeleteEndpoints() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(careerProfileService.addSkill(eq(USER_ID), any(ProfileSkillRequest.class))).thenReturn(skillResponse());
        when(careerProfileService.updateSkill(eq(USER_ID), eq(RESOURCE_ID), any(ProfileSkillRequest.class)))
                .thenReturn(skillResponse());
        when(careerProfileService.addEducation(eq(USER_ID), any(EducationRequest.class)))
                .thenReturn(educationResponse());
        when(careerProfileService.updateEducation(eq(USER_ID), eq(RESOURCE_ID), any(EducationRequest.class)))
                .thenReturn(educationResponse());

        mockMvc.perform(post("/api/v1/career-profile/skills")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Java","category":"PROGRAMMING_LANGUAGE","proficiency":"ADVANCED"}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/v1/career-profile/skills/" + RESOURCE_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Java","category":"PROGRAMMING_LANGUAGE","proficiency":"ADVANCED"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/career-profile/skills/" + RESOURCE_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/career-profile/education")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"institution":"University","degree":"BSc"}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/v1/career-profile/education/" + RESOURCE_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"institution":"University","degree":"BSc"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/career-profile/education/" + RESOURCE_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isNoContent());
    }

    @Test
    void exposesProjectAndPreferenceEndpoints() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(careerProfileService.addProject(eq(USER_ID), any(ProjectRequest.class))).thenReturn(projectResponse());
        when(careerProfileService.updateProject(eq(USER_ID), eq(RESOURCE_ID), any(ProjectRequest.class)))
                .thenReturn(projectResponse());
        when(careerProfileService.getCareerPreference(USER_ID)).thenReturn(preferenceResponse());
        when(careerProfileService.putCareerPreference(eq(USER_ID), any(CareerPreferenceRequest.class)))
                .thenReturn(preferenceResponse());

        mockMvc.perform(post("/api/v1/career-profile/projects")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Project","description":"Description","technologies":["Java"]}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/v1/career-profile/projects/" + RESOURCE_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Project","description":"Description","technologies":["Java"]}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/career-profile/projects/" + RESOURCE_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/career-profile/preferences")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.targetRoles[0]").value("Engineer"));
        mockMvc.perform(put("/api/v1/career-profile/preferences")
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currency":"INR","targetRoles":["Engineer"],"preferredLocations":["Remote"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currency").value("INR"));

        verify(careerProfileService).putCareerPreference(eq(USER_ID), any(CareerPreferenceRequest.class));
    }

    private CareerProfileResponse profileResponse() {
        return new CareerProfileResponse(
                RESOURCE_ID, "Ada Lovelace", "ada@example.com", null, null, null, null, null, null, null,
                List.of(), List.of(), List.of(), List.of(), null, Instant.now(), Instant.now()
        );
    }

    private WorkExperienceResponse workExperienceResponse() {
        return new WorkExperienceResponse(
                RESOURCE_ID, "Analytical Engines", "Engineer", EmploymentType.FULL_TIME, null,
                LocalDate.of(2020, 1, 1), null, true, null, Instant.now(), Instant.now()
        );
    }

    private ProfileSkillResponse skillResponse() {
        return new ProfileSkillResponse(
                RESOURCE_ID, "Java", SkillCategory.PROGRAMMING_LANGUAGE, ProficiencyLevel.ADVANCED,
                new BigDecimal("5.00"), Instant.now(), Instant.now()
        );
    }

    private EducationResponse educationResponse() {
        return new EducationResponse(
                RESOURCE_ID, "University", "BSc", null, null, null, null, null, null,
                Instant.now(), Instant.now()
        );
    }

    private ProjectResponse projectResponse() {
        return new ProjectResponse(
                RESOURCE_ID, "Project", "Description", null, null, null, null, null, List.of("Java"),
                Instant.now(), Instant.now()
        );
    }

    private CareerPreferenceResponse preferenceResponse() {
        return new CareerPreferenceResponse(
                RESOURCE_ID, ExperienceLevel.SENIOR, WorkMode.REMOTE, null, null, "INR", null,
                List.of("Engineer"), List.of("Remote"), Instant.now(), Instant.now()
        );
    }

    private String workExperienceJson() {
        return """
                {
                  "companyName":"Analytical Engines",
                  "jobTitle":"Engineer",
                  "employmentType":"FULL_TIME",
                  "startDate":"2020-01-01",
                  "currentlyWorking":true
                }
                """;
    }
}
