CREATE TABLE resumes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES identity_users (id) ON DELETE RESTRICT,
    title VARCHAR(150) NOT NULL CHECK (length(btrim(title)) > 0),
    active_version_id UUID,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    archived_at TIMESTAMPTZ
);

CREATE TABLE resume_versions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    resume_id UUID NOT NULL REFERENCES resumes (id) ON DELETE RESTRICT,
    version_number INTEGER NOT NULL CHECK (version_number > 0),
    origin VARCHAR(20) NOT NULL CHECK (origin IN ('UPLOAD', 'USER_EDIT', 'AI_APPROVED')),
    original_filename VARCHAR(255) CHECK (original_filename IS NULL OR length(btrim(original_filename)) > 0),
    storage_key VARCHAR(1024) CHECK (storage_key IS NULL OR length(btrim(storage_key)) > 0),
    content_type VARCHAR(100) CHECK (content_type IS NULL OR content_type IN (
        'application/pdf', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document'
    )),
    file_size_bytes BIGINT CHECK (file_size_bytes IS NULL OR file_size_bytes BETWEEN 1 AND 10485760),
    sha256_checksum VARCHAR(64) CHECK (sha256_checksum IS NULL OR sha256_checksum ~ '^[0-9a-f]{64}$'),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PROCESSING', 'READY', 'FAILED', 'REJECTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_resume_version_number UNIQUE (resume_id, version_number),
    CONSTRAINT uq_resume_version_parent_id UNIQUE (resume_id, id),
    CONSTRAINT chk_ready_version_metadata CHECK (status <> 'READY' OR (
        original_filename IS NOT NULL AND storage_key IS NOT NULL AND content_type IS NOT NULL
        AND file_size_bytes IS NOT NULL AND sha256_checksum IS NOT NULL
    ))
);

ALTER TABLE resumes ADD CONSTRAINT fk_resume_active_version
    FOREIGN KEY (id, active_version_id) REFERENCES resume_versions (resume_id, id) ON DELETE RESTRICT;

CREATE INDEX idx_resumes_user_updated ON resumes (user_id, updated_at DESC, id DESC);
