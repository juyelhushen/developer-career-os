package com.developercareeros.api.resume.dto;

import java.util.List;

public record ResumePageResponse(List<ResumeResponse> items, int page, int size,
                                 long totalElements, int totalPages) {}
