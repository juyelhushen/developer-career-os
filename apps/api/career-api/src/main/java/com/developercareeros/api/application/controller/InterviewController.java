package com.developercareeros.api.application.controller;

import com.developercareeros.api.application.dto.InterviewRequest;
import com.developercareeros.api.application.dto.InterviewResponse;
import com.developercareeros.api.application.dto.UpcomingInterviewPageResponse;
import com.developercareeros.api.application.service.InterviewService;
import com.developercareeros.api.careerprofile.security.CurrentUserProvider;
import com.developercareeros.api.common.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/applications")
public class InterviewController {
    private final InterviewService service;
    private final CurrentUserProvider currentUser;

    public InterviewController(InterviewService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping("/{applicationId}/interviews")
    public ResponseEntity<ApiResponse<InterviewResponse>> create(@PathVariable UUID applicationId,
                                                                  @Valid @RequestBody InterviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Interview created.",
                service.create(currentUser.getCurrentUserId(), applicationId, request)));
    }

    @GetMapping("/{applicationId}/interviews")
    public ApiResponse<List<InterviewResponse>> list(@PathVariable UUID applicationId) {
        return ApiResponse.success("Interviews retrieved.", service.list(currentUser.getCurrentUserId(), applicationId));
    }

    @PutMapping("/{applicationId}/interviews/{interviewId}")
    public ApiResponse<InterviewResponse> update(@PathVariable UUID applicationId, @PathVariable UUID interviewId,
            @Validated(InterviewRequest.Update.class) @RequestBody InterviewRequest request) {
        return ApiResponse.success("Interview updated.",
                service.update(currentUser.getCurrentUserId(), applicationId, interviewId, request));
    }

    @DeleteMapping("/{applicationId}/interviews/{interviewId}")
    public ResponseEntity<Void> delete(@PathVariable UUID applicationId, @PathVariable UUID interviewId) {
        service.delete(currentUser.getCurrentUserId(), applicationId, interviewId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/upcoming-interviews")
    public ApiResponse<UpcomingInterviewPageResponse> upcoming(@RequestParam MultiValueMap<String, String> parameters) {
        return ApiResponse.success("Upcoming interviews retrieved.", service.upcoming(currentUser.getCurrentUserId(), parameters));
    }
}
