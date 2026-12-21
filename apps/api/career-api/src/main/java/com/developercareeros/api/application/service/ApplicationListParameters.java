package com.developercareeros.api.application.service;

import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.common.exception.BusinessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.util.MultiValueMap;
import java.util.Set;

public record ApplicationListParameters(PageRequest pageRequest, ApplicationStatus status, String company, String title) {
    private static final Set<String> PARAMETERS = Set.of("page", "size", "sort", "status", "company", "title");
    private static final Set<String> SORT_FIELDS = Set.of("updatedAt", "createdAt", "companyName", "jobTitle", "applicationStatus", "id");

    public static ApplicationListParameters parse(MultiValueMap<String, String> params) {
        if (params.keySet().stream().anyMatch(key -> !PARAMETERS.contains(key))
                || params.values().stream().anyMatch(values -> values.size() != 1)) {
            throw invalid();
        }
        int page = number(params.getFirst("page"), 0);
        int size = number(params.getFirst("size"), 20);
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) throw invalid();
        String sortValue = params.getFirst("sort");
        String[] parts = sortValue == null ? new String[]{"updatedAt", "desc"} : sortValue.split(",", -1);
        if (parts.length != 2 || !SORT_FIELDS.contains(parts[0])
                || !(parts[1].equalsIgnoreCase("asc") || parts[1].equalsIgnoreCase("desc"))) throw invalid();
        Sort.Direction direction = Sort.Direction.fromString(parts[1]);
        Sort sort = Sort.by(direction, parts[0]);
        if (!parts[0].equals("id")) sort = sort.and(Sort.by(direction, "id"));
        ApplicationStatus status = null;
        if (params.containsKey("status")) {
            try {
                status = ApplicationStatus.valueOf(params.getFirst("status"));
            } catch (IllegalArgumentException ex) {
                throw invalid();
            }
        }
        return new ApplicationListParameters(PageRequest.of(page, size, sort), status,
                filter(params.getFirst("company")), filter(params.getFirst("title")));
    }

    private static String filter(String value) {
        if (value == null) return null;
        if (value.isBlank() || value.length() > 150) throw invalid();
        return value.trim();
    }

    private static int number(String value, int defaultValue) {
        if (value == null) return defaultValue;
        try {
            if (!value.matches("[0-9]+")) throw invalid();
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw invalid();
        }
    }

    private static BusinessException invalid() {
        return new BusinessException("INVALID_QUERY_PARAMETER", "Invalid application list parameter.");
    }
}
