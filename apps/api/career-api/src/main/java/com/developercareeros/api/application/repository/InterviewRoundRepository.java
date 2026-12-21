package com.developercareeros.api.application.repository;

import com.developercareeros.api.application.domain.entity.InterviewRound;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InterviewRoundRepository extends JpaRepository<InterviewRound, UUID> {
    Optional<InterviewRound> findByIdAndApplicationIdAndApplicationUserId(UUID id, UUID applicationId, UUID userId);
    List<InterviewRound> findByApplicationIdAndApplicationUserIdOrderByScheduledAtAscIdAsc(UUID applicationId, UUID userId);
}
