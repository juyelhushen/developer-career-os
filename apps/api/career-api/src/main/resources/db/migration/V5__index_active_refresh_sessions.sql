CREATE INDEX idx_refresh_tokens_active_session_lookup
    ON refresh_tokens (user_id, family_id, expires_at)
    WHERE revoked_at IS NULL;
