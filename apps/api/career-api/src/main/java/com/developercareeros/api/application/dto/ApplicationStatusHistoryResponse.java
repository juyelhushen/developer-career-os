package com.developercareeros.api.application.dto;

import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import java.time.Instant;

public record ApplicationStatusHistoryResponse(
        ApplicationStatus previousStatus,
        ApplicationStatus newStatus,
        Instant changedAt,
        String note
) {}
