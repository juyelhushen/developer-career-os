package com.developercareeros.api.application.repository;

import com.developercareeros.api.application.domain.entity.ApplicationStatusHistory;
import org.springframework.data.repository.Repository;
import java.util.List;
import java.util.UUID;

public interface ApplicationStatusHistoryRepository extends Repository<ApplicationStatusHistory, UUID> {
    ApplicationStatusHistory save(ApplicationStatusHistory history);
    List<ApplicationStatusHistory> findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(UUID applicationId, UUID userId);
}
