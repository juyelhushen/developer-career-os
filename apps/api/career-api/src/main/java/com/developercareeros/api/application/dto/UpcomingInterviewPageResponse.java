package com.developercareeros.api.application.dto;

import java.util.List;

public record UpcomingInterviewPageResponse(List<UpcomingInterviewResponse> items, int page, int size,
                                            long totalElements, int totalPages) {}
