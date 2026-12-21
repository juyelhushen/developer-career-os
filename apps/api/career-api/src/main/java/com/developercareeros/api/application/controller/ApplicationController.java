package com.developercareeros.api.application.controller;

import com.developercareeros.api.application.dto.ApplicationPageResponse;
import com.developercareeros.api.application.dto.ApplicationRequest;
import com.developercareeros.api.application.dto.ApplicationResponse;
import com.developercareeros.api.application.dto.ApplicationStatusRequest;
import com.developercareeros.api.application.dto.ApplicationStatusHistoryResponse;
import com.developercareeros.api.application.service.ApplicationListParameters;
import com.developercareeros.api.application.service.ApplicationService;
import com.developercareeros.api.careerprofile.security.CurrentUserProvider;
import com.developercareeros.api.common.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;
import java.util.List;

@RestController
@RequestMapping("/api/v1/applications")
public class ApplicationController {
    private final ApplicationService service;
    private final CurrentUserProvider currentUser;

    public ApplicationController(ApplicationService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ApplicationResponse>> create(@Valid @RequestBody ApplicationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Application created.",
                service.create(currentUser.getCurrentUserId(), request)));
    }

    @GetMapping
    public ApiResponse<ApplicationPageResponse> list(@RequestParam MultiValueMap<String, String> parameters) {
        return ApiResponse.success("Applications retrieved.",
                service.list(currentUser.getCurrentUserId(), ApplicationListParameters.parse(parameters)));
    }

    @GetMapping("/{id}")
    public ApiResponse<ApplicationResponse> get(@PathVariable UUID id) {
        return ApiResponse.success("Application retrieved.", service.get(currentUser.getCurrentUserId(), id));
    }

    @PutMapping("/{id}")
    public ApiResponse<ApplicationResponse> update(@PathVariable UUID id,
            @Validated(ApplicationRequest.Update.class) @RequestBody ApplicationRequest request) {
        return ApiResponse.success("Application updated.", service.update(currentUser.getCurrentUserId(), id, request));
    }

    @PostMapping("/{id}/status")
    public ApiResponse<ApplicationResponse> changeStatus(@PathVariable UUID id,
            @Valid @RequestBody ApplicationStatusRequest request) {
        return ApiResponse.success("Application status updated.", service.changeStatus(currentUser.getCurrentUserId(), id, request));
    }

    @GetMapping("/{id}/status-history")
    public ApiResponse<List<ApplicationStatusHistoryResponse>> statusHistory(@PathVariable UUID id) {
        return ApiResponse.success("Application status history retrieved.", service.statusHistory(currentUser.getCurrentUserId(), id));
    }

    @PostMapping("/{id}/archive")
    public ApiResponse<ApplicationResponse> archive(@PathVariable UUID id) {
        return ApiResponse.success("Application archived.", service.archive(currentUser.getCurrentUserId(), id, true));
    }

    @PostMapping("/{id}/restore")
    public ApiResponse<ApplicationResponse> restore(@PathVariable UUID id) {
        return ApiResponse.success("Application restored.", service.archive(currentUser.getCurrentUserId(), id, false));
    }
}
