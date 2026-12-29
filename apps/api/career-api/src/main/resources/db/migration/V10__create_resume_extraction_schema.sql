CREATE TABLE resume_extractions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    resume_document_id UUID NOT NULL,
    kind VARCHAR(12) NOT NULL DEFAULT 'ORIGINAL'
        CHECK (kind = 'ORIGINAL'),
    source_sha256 VARCHAR(64) NOT NULL CHECK (source_sha256 ~ '^[0-9a-f]{64}$'),
    source_size_bytes BIGINT NOT NULL CHECK (source_size_bytes > 0),
    schema_version INTEGER NOT NULL CHECK (schema_version > 0),
    status VARCHAR(20) NOT NULL
        CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'OCR_REQUIRED')),
    raw_text TEXT,
    text_sections TEXT,
    structured_content TEXT,
    failure_code VARCHAR(64),
    failure_message VARCHAR(255),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    confirmed_at TIMESTAMPTZ,
    last_attempt_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT uq_resume_extraction_document UNIQUE (resume_document_id),
    CONSTRAINT fk_resume_extraction_document
        FOREIGN KEY (resume_document_id, user_id, kind)
        REFERENCES resume_documents (id, user_id, kind)
        ON DELETE CASCADE,
    CONSTRAINT chk_resume_extraction_confirmed
        CHECK ((confirmed = FALSE AND confirmed_at IS NULL)
            OR (confirmed = TRUE AND confirmed_at IS NOT NULL))
);

CREATE INDEX idx_resume_extractions_owner_status
    ON resume_extractions (user_id, status, updated_at DESC);
