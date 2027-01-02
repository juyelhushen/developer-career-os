package com.developercareeros.api.resume.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class CurrentResumeSlotId implements Serializable {
    private UUID userId;
    private ResumeKind kind;

    public CurrentResumeSlotId() {
    }

    public CurrentResumeSlotId(UUID userId, ResumeKind kind) {
        this.userId = userId;
        this.kind = kind;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public ResumeKind getKind() {
        return kind;
    }

    public void setKind(ResumeKind kind) {
        this.kind = kind;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof CurrentResumeSlotId that)) return false;
        return Objects.equals(userId, that.userId) && kind == that.kind;
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, kind);
    }
}


