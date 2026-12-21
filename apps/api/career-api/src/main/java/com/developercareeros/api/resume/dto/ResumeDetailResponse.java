package com.developercareeros.api.resume.dto;

import java.util.List;

public record ResumeDetailResponse(ResumeResponse resume, List<ResumeVersionResponse> versions) {}
