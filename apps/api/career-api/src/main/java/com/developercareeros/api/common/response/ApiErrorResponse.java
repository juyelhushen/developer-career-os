package com.developercareeros.api.common.response;

import java.time.Instant;
import java.util.List;

public record ApiErrorResponse(
        boolean success,
        String code,
        String message,
        List<ApiError> errors,
        Instant timestamp
) {

    public ApiErrorResponse {
        errors = errors == null ? List.of() : List.copyOf(errors);
    }

    public static ApiErrorResponse of(String code, String message, List<ApiError> errors) {
        return new ApiErrorResponse(false, code, message, errors, Instant.now());
    }
}
