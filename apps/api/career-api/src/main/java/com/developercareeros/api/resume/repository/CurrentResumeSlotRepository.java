package com.developercareeros.api.resume.repository;

import com.developercareeros.api.resume.domain.CurrentResumeSlot;
import com.developercareeros.api.resume.domain.CurrentResumeSlotId;
import com.developercareeros.api.resume.domain.ResumeKind;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CurrentResumeSlotRepository extends JpaRepository<CurrentResumeSlot, CurrentResumeSlotId> {
    Optional<CurrentResumeSlot> findByUserIdAndKind(UUID userId, ResumeKind kind);
}

