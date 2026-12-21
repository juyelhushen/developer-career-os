package com.developercareeros.api.resume.controller;

import com.developercareeros.api.careerprofile.security.CurrentUserProvider;
import com.developercareeros.api.common.response.ApiResponse;
import com.developercareeros.api.resume.dto.*;
import com.developercareeros.api.resume.service.ResumeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/resumes")
@RequiredArgsConstructor
public class ResumeController {

        private final ResumeService service;
        private final CurrentUserProvider currentUser;

        @PostMapping
        public ResponseEntity<ApiResponse<ResumeResponse>> create(@Valid @RequestBody ResumeRequest request) {
            return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Resume created.",
                    service.create(currentUser.getCurrentUserId(), request)));
        }

        @GetMapping
        public ApiResponse<ResumePageResponse> list(@RequestParam MultiValueMap<String, String> parameters) {
        return ApiResponse.success("Resumes retrieved.", service.list(currentUser.getCurrentUserId(), parameters));
    }

    @GetMapping("/{id}")
    public ApiResponse<ResumeDetailResponse> get(@PathVariable UUID id) {
        return ApiResponse.success("Resume retrieved.", service.get(currentUser.getCurrentUserId(), id));
    }

    @PutMapping("/{id}")
    public ApiResponse<ResumeResponse> update(@PathVariable UUID id,
            @Validated(ResumeRequest.Update.class) @RequestBody ResumeRequest request) {
        return ApiResponse.success("Resume updated.", service.update(currentUser.getCurrentUserId(), id, request));
    }

    @PostMapping("/{id}/archive")
    public ApiResponse<ResumeResponse> archive(@PathVariable UUID id) {
        return ApiResponse.success("Resume archived.", service.archive(currentUser.getCurrentUserId(), id, true));
    }

    @PostMapping("/{id}/restore")
    public ApiResponse<ResumeResponse> restore(@PathVariable UUID id) {
        return ApiResponse.success("Resume restored.", service.archive(currentUser.getCurrentUserId(), id, false));
    }

    @PostMapping("/{id}/active-version")
    public ApiResponse<ResumeResponse> selectVersion(@PathVariable UUID id,
            @Valid @RequestBody SelectResumeVersionRequest request) {
        return ApiResponse.success("Active resume version selected.",
                service.selectVersion(currentUser.getCurrentUserId(), id, request));
    }
}
