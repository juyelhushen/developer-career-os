package com.developercareeros.api.application.mapper;

import com.developercareeros.api.application.domain.entity.JobApplication;
import com.developercareeros.api.application.dto.ApplicationRequest;
import com.developercareeros.api.application.dto.ApplicationResponse;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class ApplicationMapper {
    public void replace(JobApplication entity, ApplicationRequest request) {
        entity.setCompanyName(request.companyName().trim());
        entity.setJobTitle(request.jobTitle().trim());
        entity.setDescription(request.description());
        String url = request.jobUrl();
        if (url != null && !url.isBlank()) {
            url = url.trim();
            int colon = url.indexOf(':');
            url = url.substring(0, colon).toLowerCase(Locale.ROOT) + url.substring(colon);
        } else {
            url = null;
        }
        entity.setJobUrl(url);
        entity.setLocation(request.location());
        entity.setWorkMode(request.workMode());
        entity.setEmploymentType(request.employmentType());
        entity.setMinimumSalary(request.minimumSalary());
        entity.setMaximumSalary(request.maximumSalary());
        entity.setCurrency(request.currency());
        entity.setSource(request.source());
        entity.setPostedDate(request.postedDate());
        entity.setAppliedDate(request.appliedDate());
        entity.setNotes(request.notes());
    }

    public ApplicationResponse toResponse(JobApplication entity) {
        return new ApplicationResponse(entity.getId(), entity.getCompanyName(), entity.getJobTitle(),
                entity.getDescription(), entity.getJobUrl(), entity.getLocation(), entity.getWorkMode(),
                entity.getEmploymentType(), entity.getMinimumSalary(), entity.getMaximumSalary(),
                entity.getCurrency(), entity.getSource(), entity.getPostedDate(), entity.getApplicationStatus(),
                entity.getAppliedDate(), entity.getNotes(), entity.getVersion(), entity.getCreatedAt(),
                entity.getUpdatedAt(), entity.getArchivedAt());
    }
}
