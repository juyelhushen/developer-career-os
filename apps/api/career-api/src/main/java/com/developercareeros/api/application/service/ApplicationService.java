package com.developercareeros.api.application.service;

import com.developercareeros.api.application.domain.entity.ApplicationStatusHistory;
import com.developercareeros.api.application.domain.entity.JobApplication;
import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.application.dto.ApplicationPageResponse;
import com.developercareeros.api.application.dto.ApplicationRequest;
import com.developercareeros.api.application.dto.ApplicationResponse;
import com.developercareeros.api.application.dto.ApplicationStatusRequest;
import com.developercareeros.api.application.dto.ApplicationStatusHistoryResponse;
import com.developercareeros.api.application.mapper.ApplicationMapper;
import com.developercareeros.api.application.repository.ApplicationStatusHistoryRepository;
import com.developercareeros.api.application.repository.JobApplicationRepository;
import com.developercareeros.api.common.exception.ResourceNotFoundException;
import com.developercareeros.api.common.exception.BusinessException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.List;
import java.util.UUID;

@Service
public class ApplicationService {
    private final JobApplicationRepository applications;
    private final ApplicationStatusHistoryRepository history;
    private final ApplicationMapper mapper;
    private final EntityManager entityManager;

    public ApplicationService(JobApplicationRepository applications, ApplicationStatusHistoryRepository history,
                              ApplicationMapper mapper, EntityManager entityManager) {
        this.applications = applications;
        this.history = history;
        this.mapper = mapper;
        this.entityManager = entityManager;
    }

    @Transactional
    public ApplicationResponse create(UUID userId, ApplicationRequest request) {
        JobApplication application = new JobApplication(userId, request.companyName(), request.jobTitle());
        mapper.replace(application, request);
        applications.saveAndFlush(application);
        history.save(new ApplicationStatusHistory(application, null, application.getApplicationStatus(), Instant.now(), null));
        applications.flush();
        return mapper.toResponse(application);
    }

    @Transactional(readOnly = true)
    public ApplicationPageResponse list(UUID userId, ApplicationListParameters parameters) {
        Specification<JobApplication> specification = (root, query, cb) -> {
            var conditions = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            conditions.add(cb.equal(root.get("userId"), userId));
            conditions.add(cb.isNull(root.get("archivedAt")));
            if (parameters.status() != null) conditions.add(cb.equal(root.get("applicationStatus"), parameters.status()));
            if (parameters.company() != null) conditions.add(cb.like(cb.lower(root.get("companyName")), pattern(parameters.company()), '\\'));
            if (parameters.title() != null) conditions.add(cb.like(cb.lower(root.get("jobTitle")), pattern(parameters.title()), '\\'));
            return cb.and(conditions.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        var page = applications.findAll(specification, parameters.pageRequest());
        return new ApplicationPageResponse(page.getContent().stream().map(mapper::toResponse).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ApplicationResponse get(UUID userId, UUID id) {
        return mapper.toResponse(owned(userId, id));
    }

    @Transactional
    public ApplicationResponse update(UUID userId, UUID id, ApplicationRequest request) {
        JobApplication entity = owned(userId, id);
        if (request.expectedVersion() == null || entity.getVersion() != request.expectedVersion()) {
            throw new OptimisticLockException("Version mismatch");
        }
        entityManager.lock(entity, LockModeType.OPTIMISTIC);
        mapper.replace(entity, request);
        applications.flush();
        return mapper.toResponse(entity);
    }

    @Transactional
    public ApplicationResponse changeStatus(UUID userId, UUID id, ApplicationStatusRequest request) {
        JobApplication entity = owned(userId, id);
        if (request.expectedVersion() == null || entity.getVersion() != request.expectedVersion()) {
            throw new OptimisticLockException("Version mismatch");
        }
        var previousStatus = entity.getApplicationStatus();
        var newStatus = ApplicationStatus.valueOf(request.status());
        if (previousStatus == newStatus) {
            throw new BusinessException("SAME_APPLICATION_STATUS", "Application already has this status.");
        }
        entity.setApplicationStatus(newStatus);
        applications.flush();
        history.save(new ApplicationStatusHistory(entity, previousStatus, newStatus, Instant.now(), request.note()));
        applications.flush();
        return mapper.toResponse(entity);
    }

    @Transactional(readOnly = true)
    public List<ApplicationStatusHistoryResponse> statusHistory(UUID userId, UUID id) {
        owned(userId, id);
        return history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(id, userId).stream()
                .map(entry -> new ApplicationStatusHistoryResponse(entry.getPreviousStatus(), entry.getNewStatus(),
                        entry.getChangedAt(), entry.getNote()))
                .toList();
    }

    @Transactional
    public ApplicationResponse archive(UUID userId, UUID id, boolean archive) {
        JobApplication entity = owned(userId, id);
        if (archive && entity.getArchivedAt() == null) entity.setArchivedAt(Instant.now());
        if (!archive && entity.getArchivedAt() != null) entity.setArchivedAt(null);
        applications.flush();
        return mapper.toResponse(entity);
    }

    private JobApplication owned(UUID userId, UUID id) {
        return applications.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));
    }

    private static String pattern(String value) {
        return "%" + value.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
