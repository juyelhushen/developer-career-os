package com.developercareeros.api.application.dto;

import java.util.List;

public record ApplicationPageResponse(List<ApplicationResponse> items, int page, int size,
                                      long totalElements, int totalPages) {}
