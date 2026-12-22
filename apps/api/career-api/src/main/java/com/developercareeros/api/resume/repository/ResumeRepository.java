package com.developercareeros.api.resume.repository;

import com.developercareeros.api.resume.domain.Resume;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.Repository;
import java.util.Optional;
import java.util.UUID;

public interface ResumeRepository extends Repository<Resume, UUID> {
    Resume saveAndFlush(Resume resume);
    void flush();
    Optional<Resume> findByIdAndUserId(UUID id, UUID userId);
    Page<Resume> findByUserIdAndArchivedAtIsNullOrderByUpdatedAtDescIdDesc(UUID userId, Pageable pageable);
    Page<Resume> findByUserIdAndArchivedAtIsNotNullOrderByUpdatedAtDescIdDesc(UUID userId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Resume> findWithLockByIdAndUserId(UUID id, UUID userId);
}
