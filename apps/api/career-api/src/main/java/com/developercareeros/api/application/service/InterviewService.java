package com.developercareeros.api.application.service;

import com.developercareeros.api.application.domain.entity.InterviewRound;
import com.developercareeros.api.application.domain.entity.JobApplication;
import com.developercareeros.api.application.domain.enums.InterviewStatus;
import com.developercareeros.api.application.domain.enums.InterviewType;
import com.developercareeros.api.application.dto.InterviewRequest;
import com.developercareeros.api.application.dto.InterviewResponse;
import com.developercareeros.api.application.dto.UpcomingInterviewPageResponse;
import com.developercareeros.api.application.mapper.InterviewMapper;
import com.developercareeros.api.application.repository.InterviewRoundRepository;
import com.developercareeros.api.application.repository.JobApplicationRepository;
import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.common.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class InterviewService {
    private final JobApplicationRepository applications;
    private final InterviewRoundRepository interviews;
    private final InterviewMapper mapper;
    private final EntityManager entityManager;

    public InterviewService(JobApplicationRepository applications, InterviewRoundRepository interviews,
                            InterviewMapper mapper, EntityManager entityManager) {
        this.applications = applications;
        this.interviews = interviews;
        this.mapper = mapper;
        this.entityManager = entityManager;
    }

    @Transactional
    public InterviewResponse create(UUID userId, UUID applicationId, InterviewRequest request) {
        JobApplication application = ownedApplication(userId, applicationId);
        var interview = new InterviewRound(application, request.roundName(), InterviewType.valueOf(request.interviewType()),
                InterviewStatus.valueOf(request.status()), request.scheduledAt());
        mapper.replace(interview, request);
        return mapper.toResponse(interviews.saveAndFlush(interview));
    }

    @Transactional(readOnly = true)
    public List<InterviewResponse> list(UUID userId, UUID applicationId) {
        ownedApplication(userId, applicationId);
        return interviews.findOwnedOrdered(applicationId, userId).stream().map(mapper::toResponse).toList();
    }

    @Transactional
    public InterviewResponse update(UUID userId, UUID applicationId, UUID interviewId, InterviewRequest request) {
        InterviewRound interview = ownedInterview(userId, applicationId, interviewId);
        if (request.expectedVersion() == null || interview.getVersion() != request.expectedVersion()) {
            throw new OptimisticLockException("Version mismatch");
        }
        entityManager.lock(interview, LockModeType.OPTIMISTIC);
        mapper.replace(interview, request);
        interviews.flush();
        return mapper.toResponse(interview);
    }

    @Transactional
    public void delete(UUID userId, UUID applicationId, UUID interviewId) {
        interviews.delete(ownedInterview(userId, applicationId, interviewId));
        interviews.flush();
    }

    @Transactional(readOnly = true)
    public UpcomingInterviewPageResponse upcoming(UUID userId, MultiValueMap<String, String> parameters) {
        if (parameters.keySet().stream().anyMatch(key -> !Set.of("page", "size").contains(key))) {
            throw new BusinessException("INVALID_QUERY_PARAMETER", "Invalid upcoming interview list parameter.");
        }
        var parsed = ApplicationListParameters.parse(parameters).pageRequest();
        var page = interviews.findUpcoming(userId, InterviewStatus.SCHEDULED, Instant.now(),
                PageRequest.of(parsed.getPageNumber(), parsed.getPageSize()));
        return new UpcomingInterviewPageResponse(page.getContent().stream().map(mapper::toUpcoming).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    private JobApplication ownedApplication(UUID userId, UUID applicationId) {
        return applications.findByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));
    }

    private InterviewRound ownedInterview(UUID userId, UUID applicationId, UUID interviewId) {
        ownedApplication(userId, applicationId);
        return interviews.findByIdAndApplicationIdAndApplicationUserId(interviewId, applicationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview not found."));
    }
}
