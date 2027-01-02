CREATE TABLE document_storage_objects (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES identity_users (id) ON DELETE RESTRICT,
    provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL' CHECK (provider IN ('LOCAL')),
    storage_key VARCHAR(64) NOT NULL,
    purpose VARCHAR(32) NOT NULL CHECK (purpose IN (
        'ORIGINAL_UPLOAD', 'UPDATED_PDF_OUTPUT', 'UPDATED_DOCX_OUTPUT'
    )),
    state VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE'
        CHECK (state IN ('STAGED', 'AVAILABLE', 'DELETE_PENDING', 'DELETED')),
    sha256 VARCHAR(64) NOT NULL CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0),
    content_type VARCHAR(127) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT uq_document_storage_provider_key UNIQUE (provider, storage_key),
    CONSTRAINT uq_document_storage_id_owner_purpose UNIQUE (id, user_id, purpose)
);

CREATE INDEX idx_document_storage_user_purpose ON document_storage_objects (user_id, purpose);

CREATE TABLE resume_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES identity_users (id) ON DELETE RESTRICT,
    kind VARCHAR(12) NOT NULL CHECK (kind IN ('ORIGINAL', 'UPDATED')),
    lifecycle_state VARCHAR(20) NOT NULL
        CHECK (lifecycle_state IN ('STAGED', 'AVAILABLE', 'RETIRED', 'DELETE_PENDING', 'DELETED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    retired_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT uq_resume_documents_id_owner_kind UNIQUE (id, user_id, kind),
    CONSTRAINT uq_resume_documents_id_owner_kind_state UNIQUE (id, user_id, kind, lifecycle_state)
);

CREATE INDEX idx_resume_documents_user_kind_state
    ON resume_documents (user_id, kind, lifecycle_state, created_at DESC);

CREATE TABLE resume_document_files (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    resume_document_id UUID NOT NULL,
    kind VARCHAR(12) NOT NULL CHECK (kind IN ('ORIGINAL', 'UPDATED')),
    format VARCHAR(8) NOT NULL CHECK (format IN ('PDF', 'DOCX')),
    file_role VARCHAR(20) NOT NULL CHECK (file_role IN ('ORIGINAL_UPLOAD', 'APPROVED_OUTPUT')),
    storage_purpose VARCHAR(32) NOT NULL CHECK (storage_purpose IN (
        'ORIGINAL_UPLOAD', 'UPDATED_PDF_OUTPUT', 'UPDATED_DOCX_OUTPUT'
    )),
    storage_object_id UUID NOT NULL,
    original_filename VARCHAR(255) NOT NULL CHECK (length(btrim(original_filename)) > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT chk_resume_document_file_role_purpose CHECK (
        (kind = 'ORIGINAL' AND file_role = 'ORIGINAL_UPLOAD' AND storage_purpose = 'ORIGINAL_UPLOAD')
        OR
        (kind = 'UPDATED' AND file_role = 'APPROVED_OUTPUT'
            AND ((format = 'PDF' AND storage_purpose = 'UPDATED_PDF_OUTPUT')
                OR (format = 'DOCX' AND storage_purpose = 'UPDATED_DOCX_OUTPUT')))
    ),
    CONSTRAINT uq_resume_document_file_id_owner_document_format
        UNIQUE (id, user_id, resume_document_id, kind, format),
    CONSTRAINT uq_resume_document_file_storage_object UNIQUE (storage_object_id),
    CONSTRAINT fk_resume_document_files_document
        FOREIGN KEY (resume_document_id, user_id, kind)
        REFERENCES resume_documents (id, user_id, kind) ON DELETE RESTRICT,
    CONSTRAINT fk_resume_document_files_storage
        FOREIGN KEY (storage_object_id, user_id, storage_purpose)
        REFERENCES document_storage_objects (id, user_id, purpose) ON DELETE RESTRICT
);

CREATE UNIQUE INDEX uq_resume_document_original_file
    ON resume_document_files (resume_document_id) WHERE kind = 'ORIGINAL';
CREATE UNIQUE INDEX uq_resume_document_updated_format
    ON resume_document_files (resume_document_id, format) WHERE kind = 'UPDATED';
CREATE INDEX idx_resume_document_files_owner_document
    ON resume_document_files (user_id, resume_document_id, kind);

CREATE TABLE resume_document_artifact_sets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    resume_document_id UUID NOT NULL,
    kind VARCHAR(12) NOT NULL CHECK (kind IN ('ORIGINAL', 'UPDATED')),
    original_file_id UUID,
    original_format VARCHAR(8),
    pdf_file_id UUID,
    pdf_format VARCHAR(8) NOT NULL DEFAULT 'PDF' CHECK (pdf_format = 'PDF'),
    docx_file_id UUID,
    docx_format VARCHAR(8) NOT NULL DEFAULT 'DOCX' CHECK (docx_format = 'DOCX'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_resume_document_artifact_set_document UNIQUE (resume_document_id),
    CONSTRAINT uq_resume_document_artifact_set_owner_document_kind
        UNIQUE (id, user_id, resume_document_id, kind),
    CONSTRAINT chk_resume_document_artifact_set_complete CHECK (
        (kind = 'ORIGINAL'
            AND original_file_id IS NOT NULL
            AND original_format IS NOT NULL
            AND original_format IN ('PDF', 'DOCX')
            AND pdf_file_id IS NULL
            AND docx_file_id IS NULL)
        OR
        (kind = 'UPDATED'
            AND original_file_id IS NULL
            AND original_format IS NULL
            AND pdf_file_id IS NOT NULL
            AND docx_file_id IS NOT NULL
            AND pdf_file_id <> docx_file_id)
    ),
    CONSTRAINT fk_resume_artifact_set_document
        FOREIGN KEY (resume_document_id, user_id, kind)
        REFERENCES resume_documents (id, user_id, kind) ON DELETE RESTRICT,
    CONSTRAINT fk_resume_artifact_set_original_file
        FOREIGN KEY (original_file_id, user_id, resume_document_id, kind, original_format)
        REFERENCES resume_document_files (id, user_id, resume_document_id, kind, format) ON DELETE RESTRICT,
    CONSTRAINT fk_resume_artifact_set_pdf_file
        FOREIGN KEY (pdf_file_id, user_id, resume_document_id, kind, pdf_format)
        REFERENCES resume_document_files (id, user_id, resume_document_id, kind, format) ON DELETE RESTRICT,
    CONSTRAINT fk_resume_artifact_set_docx_file
        FOREIGN KEY (docx_file_id, user_id, resume_document_id, kind, docx_format)
        REFERENCES resume_document_files (id, user_id, resume_document_id, kind, format) ON DELETE RESTRICT
);

CREATE TABLE current_resume_slots (
    user_id UUID NOT NULL REFERENCES identity_users (id) ON DELETE RESTRICT,
    kind VARCHAR(12) NOT NULL CHECK (kind IN ('ORIGINAL', 'UPDATED')),
    current_document_id UUID,
    current_artifact_set_id UUID,
    current_document_state VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE'
        CHECK (current_document_state = 'AVAILABLE'),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_current_resume_slots PRIMARY KEY (user_id, kind),
    CONSTRAINT chk_current_resume_slot_pair CHECK (
        (current_document_id IS NULL AND current_artifact_set_id IS NULL)
        OR (current_document_id IS NOT NULL AND current_artifact_set_id IS NOT NULL)
    ),
    CONSTRAINT fk_current_resume_slot_document
        FOREIGN KEY (current_document_id, user_id, kind, current_document_state)
        REFERENCES resume_documents (id, user_id, kind, lifecycle_state)
        ON DELETE RESTRICT DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT fk_current_resume_slot_artifact_set
        FOREIGN KEY (current_artifact_set_id, user_id, current_document_id, kind)
        REFERENCES resume_document_artifact_sets (id, user_id, resume_document_id, kind) ON DELETE RESTRICT
);

