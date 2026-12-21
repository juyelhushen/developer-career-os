package com.developercareeros.api.application.repository;

import com.developercareeros.api.application.domain.entity.InterviewRound;
import com.developercareeros.api.application.domain.enums.InterviewStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InterviewRoundRepository extends JpaRepository<InterviewRound, UUID> {
    Optional<InterviewRound> findByIdAndApplicationIdAndApplicationUserId(UUID id, UUID applicationId, UUID userId);
    List<InterviewRound> findByApplicationIdAndApplicationUserIdOrderByScheduledAtAscIdAsc(UUID applicationId, UUID userId);

    @Query("""
            select i from InterviewRound i
            where i.application.id = :applicationId and i.application.userId = :userId
            order by case when i.scheduledAt is null then 1 else 0 end, i.scheduledAt, i.id
            """)
    List<InterviewRound> findOwnedOrdered(@Param("applicationId") UUID applicationId, @Param("userId") UUID userId);

    @EntityGraph(attributePaths = "application")
    @Query(value = """
            select i from InterviewRound i
            where i.application.userId = :userId and i.application.archivedAt is null
                and i.status = :status and i.scheduledAt >= :now
            order by i.scheduledAt, i.id
            """, countQuery = """
            select count(i) from InterviewRound i
            where i.application.userId = :userId and i.application.archivedAt is null
                and i.status = :status and i.scheduledAt >= :now
            """)
    Page<InterviewRound> findUpcoming(@Param("userId") UUID userId, @Param("status") InterviewStatus status,
                                      @Param("now") Instant now, Pageable pageable);
}
