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
import com.developercareeros.api.careerprofile.security.CurrentUserProvider;
import com.developercareeros.api.careerprofile.service.CareerProfileService;
import com.developercareeros.api.common.response.ApiErrorResponse;
import com.developercareeros.api.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/career-profile")
@Tag(name = "Career Profile", description = "Manage the current user's career profile and related details.")
public class CareerProfileController {

    private final CareerProfileService careerProfileService;
    private final CurrentUserProvider currentUserProvider;

    public CareerProfileController(
            CareerProfileService careerProfileService,
            CurrentUserProvider currentUserProvider
    ) {
        this.careerProfileService = careerProfileService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    @Operation(summary = "Create the current user's career profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Profile created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or profile already exists",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<CareerProfileResponse>> createProfile(
            @Valid @RequestBody CreateCareerProfileRequest request
    ) {
        var response = careerProfileService.createProfile(currentUserProvider.getCurrentUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Career profile created.", response));
    }

    @GetMapping
    @Operation(summary = "Get the current user's complete career profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Profile retrieved"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Profile not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<CareerProfileResponse>> getProfile() {
        var response = careerProfileService.getProfile(currentUserProvider.getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success("Career profile retrieved.", response));
    }

    @PutMapping
    @Operation(summary = "Replace editable fields on the current user's career profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Profile updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Profile not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<CareerProfileResponse>> updateProfile(
            @Valid @RequestBody UpdateCareerProfileRequest request
    ) {
        var response = careerProfileService.updateProfile(currentUserProvider.getCurrentUserId(), request);
        return ResponseEntity.ok(ApiResponse.success("Career profile updated.", response));
    }

    @PostMapping("/experiences")
    @Operation(summary = "Add a work experience")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Work experience created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<WorkExperienceResponse>> addWorkExperience(
            @Valid @RequestBody WorkExperienceRequest request
    ) {
        var response = careerProfileService.addWorkExperience(currentUserProvider.getCurrentUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Work experience created.", response));
    }

    @PutMapping("/experiences/{experienceId}")
    @Operation(summary = "Update a work experience")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Work experience updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Work experience not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<WorkExperienceResponse>> updateWorkExperience(
            @PathVariable UUID experienceId,
            @Valid @RequestBody WorkExperienceRequest request
    ) {
        var response = careerProfileService.updateWorkExperience(
                currentUserProvider.getCurrentUserId(), experienceId, request
        );
        return ResponseEntity.ok(ApiResponse.success("Work experience updated.", response));
    }

    @DeleteMapping("/experiences/{experienceId}")
    @Operation(summary = "Delete a work experience")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "Work experience deleted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Work experience not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<Void> deleteWorkExperience(@PathVariable UUID experienceId) {
        careerProfileService.deleteWorkExperience(currentUserProvider.getCurrentUserId(), experienceId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/skills")
    @Operation(summary = "Add a skill")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Skill created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid or duplicate skill",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<ProfileSkillResponse>> addSkill(
            @Valid @RequestBody ProfileSkillRequest request
    ) {
        var response = careerProfileService.addSkill(currentUserProvider.getCurrentUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Skill created.", response));
    }

    @PutMapping("/skills/{skillId}")
    @Operation(summary = "Update a skill")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Skill updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Skill not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<ProfileSkillResponse>> updateSkill(
            @PathVariable UUID skillId,
            @Valid @RequestBody ProfileSkillRequest request
    ) {
        var response = careerProfileService.updateSkill(currentUserProvider.getCurrentUserId(), skillId, request);
        return ResponseEntity.ok(ApiResponse.success("Skill updated.", response));
    }

    @DeleteMapping("/skills/{skillId}")
    @Operation(summary = "Delete a skill")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "Skill deleted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Skill not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<Void> deleteSkill(@PathVariable UUID skillId) {
        careerProfileService.deleteSkill(currentUserProvider.getCurrentUserId(), skillId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/education")
    @Operation(summary = "Add an education record")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Education created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<EducationResponse>> addEducation(
            @Valid @RequestBody EducationRequest request
    ) {
        var response = careerProfileService.addEducation(currentUserProvider.getCurrentUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Education created.", response));
    }

    @PutMapping("/education/{educationId}")
    @Operation(summary = "Update an education record")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Education updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Education not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<EducationResponse>> updateEducation(
            @PathVariable UUID educationId,
            @Valid @RequestBody EducationRequest request
    ) {
        var response = careerProfileService.updateEducation(
                currentUserProvider.getCurrentUserId(), educationId, request
        );
        return ResponseEntity.ok(ApiResponse.success("Education updated.", response));
    }

    @DeleteMapping("/education/{educationId}")
    @Operation(summary = "Delete an education record")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "Education deleted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Education not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<Void> deleteEducation(@PathVariable UUID educationId) {
        careerProfileService.deleteEducation(currentUserProvider.getCurrentUserId(), educationId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/projects")
    @Operation(summary = "Add a project and its technologies")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Project created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<ProjectResponse>> addProject(@Valid @RequestBody ProjectRequest request) {
        var response = careerProfileService.addProject(currentUserProvider.getCurrentUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Project created.", response));
    }

    @PutMapping("/projects/{projectId}")
    @Operation(summary = "Update a project and its technologies")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Project updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Project not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<ProjectResponse>> updateProject(
            @PathVariable UUID projectId,
            @Valid @RequestBody ProjectRequest request
    ) {
        var response = careerProfileService.updateProject(currentUserProvider.getCurrentUserId(), projectId, request);
        return ResponseEntity.ok(ApiResponse.success("Project updated.", response));
    }

    @DeleteMapping("/projects/{projectId}")
    @Operation(summary = "Delete a project and its technologies")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "Project deleted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Project not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<Void> deleteProject(@PathVariable UUID projectId) {
        careerProfileService.deleteProject(currentUserProvider.getCurrentUserId(), projectId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/preferences")
    @Operation(summary = "Get the current user's career preferences")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Preferences retrieved"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Preferences not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<CareerPreferenceResponse>> getCareerPreference() {
        var response = careerProfileService.getCareerPreference(currentUserProvider.getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success("Career preferences retrieved.", response));
    }

    @PutMapping("/preferences")
    @Operation(summary = "Create or replace the current user's career preferences")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Preferences created or updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Profile not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<CareerPreferenceResponse>> putCareerPreference(
            @Valid @RequestBody CareerPreferenceRequest request
    ) {
        var response = careerProfileService.putCareerPreference(currentUserProvider.getCurrentUserId(), request);
        return ResponseEntity.ok(ApiResponse.success("Career preferences saved.", response));
    }
}
