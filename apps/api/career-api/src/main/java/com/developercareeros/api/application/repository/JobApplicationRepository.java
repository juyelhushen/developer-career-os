package com.developercareeros.api.application.repository;

import com.developercareeros.api.application.domain.entity.JobApplication;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.Optional;
import java.util.UUID;

public interface JobApplicationRepository extends JpaRepository<JobApplication, UUID>, JpaSpecificationExecutor<JobApplication> {
    Optional<JobApplication> findByIdAndUserId(UUID id, UUID userId);
    Page<JobApplication> findByUserIdAndArchivedAtIsNullOrderByUpdatedAtDescIdDesc(UUID userId, Pageable pageable);
}
