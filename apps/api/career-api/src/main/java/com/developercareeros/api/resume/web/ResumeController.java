package com.developercareeros.api.resume.web;

import com.developercareeros.api.ai.resume.ResumeAnalysisState;
import com.developercareeros.api.ai.resume.ResumeDocumentAnalysisService;
import com.developercareeros.api.careerprofile.security.CurrentUserProvider;
import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.common.response.ApiResponse;
import com.developercareeros.api.resume.dto.ResumeAnalysisResponse;
import com.developercareeros.api.resume.dto.ResumeDocumentResponse;
import com.developercareeros.api.resume.dto.ResumeExtractedContentResponse;
import com.developercareeros.api.resume.dto.ResumeExtractionResponse;
import com.developercareeros.api.resume.dto.ResumeExtractionUpdateRequest;
import com.developercareeros.api.resume.service.ResumeExtractionService;
import com.developercareeros.api.resume.service.ResumeManagementService;
import com.developercareeros.api.resume.service.ResumeUploadProperties;
import com.developercareeros.api.resume.service.ResumeUploadValidator;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import jakarta.validation.Valid;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/resumes/original")
public class ResumeController {
    private final ResumeManagementService service;
    private final CurrentUserProvider currentUser;
    private final ResumeUploadValidator validator;
    private final ResumeUploadProperties uploadProperties;
    private final ResumeExtractionService extractionService;
    private final ResumeDocumentAnalysisService documentAnalysisService;

    public ResumeController(ResumeManagementService service, CurrentUserProvider currentUser,
                            ResumeUploadValidator validator, ResumeUploadProperties uploadProperties,
                            ResumeExtractionService extractionService,
                            ResumeDocumentAnalysisService documentAnalysisService) {
        this.service = service;
        this.currentUser = currentUser;
        this.validator = validator;
        this.uploadProperties = uploadProperties;
        this.extractionService = extractionService;
        this.documentAnalysisService = documentAnalysisService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ResumeDocumentResponse>> stageOriginal(
            @RequestParam("file") @NotNull MultipartFile file) {
        byte[] bytes;
        try {
            if (file.getSize() > uploadProperties.getMaxSize().toBytes()) {
                throw new PayloadTooLargeException("The uploaded resume exceeds the configured size limit.");
            }
            try (var input = file.getInputStream()) {
                bytes = validator.validate(
                        StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : null,
                        input
                ).bytes();
            }
        } catch (IOException exception) {
            throw new BusinessException("UPLOAD_READ_FAILED", "The uploaded file could not be read.");
        }
        var response = service.stageOriginal(currentUser.getCurrentUserId(),
                StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : null,
                bytes);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Original resume staged for processing and review.", response));
    }

    @GetMapping
    public ApiResponse<ResumeDocumentResponse> getCurrentOriginal() {
        return ApiResponse.success("Current original resume retrieved.",
                service.getCurrentOriginal(currentUser.getCurrentUserId()));
    }

    @GetMapping("/download")
    public ResponseEntity<byte[]> downloadCurrentOriginal() {
        var download = service.downloadCurrentOriginal(currentUser.getCurrentUserId());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(download.mediaType()));
        headers.setContentLength(download.content().length);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(download.filename(), StandardCharsets.UTF_8).build());
        headers.setCacheControl(CacheControl.noStore());
        headers.set("X-Content-Type-Options", "nosniff");
        return ResponseEntity.ok().headers(headers).body(download.content());
    }

    @PostMapping("/{resumeDocumentId}/extraction")
    public ResponseEntity<ApiResponse<ResumeExtractionResponse>> startExtraction(
            @PathVariable UUID resumeDocumentId
    ) {
        ResumeExtractionResponse response =
                extractionService.start(currentUser.getCurrentUserId(), resumeDocumentId);
        return ResponseEntity.accepted()
                .body(ApiResponse.success("Resume extraction requested.", response));
    }

    @GetMapping("/{resumeDocumentId}/extraction")
    public ApiResponse<ResumeExtractedContentResponse> getExtraction(
            @PathVariable UUID resumeDocumentId
    ) {
        return ApiResponse.success("Resume extraction retrieved.",
                extractionService.content(currentUser.getCurrentUserId(), resumeDocumentId));
    }

    @GetMapping("/{resumeDocumentId}/extraction/status")
    public ApiResponse<ResumeExtractionResponse> getExtractionStatus(
            @PathVariable UUID resumeDocumentId
    ) {
        return ApiResponse.success("Resume extraction status retrieved.",
                extractionService.status(currentUser.getCurrentUserId(), resumeDocumentId));
    }

    @PostMapping("/{resumeDocumentId}/analysis")
    public ApiResponse<ResumeAnalysisResponse> analyzeOriginal(
            @PathVariable UUID resumeDocumentId
    ) {
        ResumeAnalysisState state = documentAnalysisService.analyze(
                currentUser.getCurrentUserId(),
                resumeDocumentId
        );
        ResumeAnalysisResponse response = new ResumeAnalysisResponse(
                state.analysisStatus().orElseThrow().name(),
                state.extractedInformation().orElseThrow(),
                state.evaluation().orElseThrow(),
                state.feedback().orElseThrow()
        );
        return ApiResponse.success("Resume analysis completed.", response);
    }

    @PutMapping("/{resumeDocumentId}/extraction")
    public ApiResponse<ResumeExtractedContentResponse> updateExtractionDraft(
            @PathVariable UUID resumeDocumentId,
            @Valid @org.springframework.web.bind.annotation.RequestBody
            ResumeExtractionUpdateRequest request
    ) {
        return ApiResponse.success("Resume extraction draft saved.",
                extractionService.updateDraft(
                        currentUser.getCurrentUserId(),
                        resumeDocumentId,
                        request
                ));
    }
}
