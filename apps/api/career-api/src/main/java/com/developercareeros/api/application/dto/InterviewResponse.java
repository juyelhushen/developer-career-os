package com.developercareeros.api.application.dto;

import com.developercareeros.api.application.domain.enums.InterviewStatus;
import com.developercareeros.api.application.domain.enums.InterviewType;
import java.time.Instant;
import java.util.UUID;

public record InterviewResponse(
        UUID id, UUID applicationId, String roundName, InterviewType interviewType,
        Instant scheduledAt, InterviewStatus status, String interviewerName, String notes,
        String feedback, String outcome, long version, Instant createdAt, Instant updatedAt
) {}
