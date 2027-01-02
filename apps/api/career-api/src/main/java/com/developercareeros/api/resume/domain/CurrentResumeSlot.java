package com.developercareeros.api.resume.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "current_resume_slots")
@IdClass(CurrentResumeSlotId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CurrentResumeSlot {
    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12, updatable = false)
    private ResumeKind kind;

    @Column(name = "current_document_id")
    private UUID currentDocumentId;

    @Column(name = "current_artifact_set_id")
    private UUID currentArtifactSetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_document_state", nullable = false, length = 20)
    private ResumeLifecycleState currentDocumentState = ResumeLifecycleState.AVAILABLE;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public CurrentResumeSlot(UUID userId, ResumeKind kind) {
        this.userId = userId;
        this.kind = kind;
        this.updatedAt = Instant.now();
    }
}
