CREATE TABLE storage_operations (
    operation_id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES identity_users (id) ON DELETE RESTRICT,
    operation_type VARCHAR(16) NOT NULL CHECK (operation_type IN ('UPLOAD', 'PROMOTION')),
    status VARCHAR(32) NOT NULL CHECK (status IN ('RESERVED', 'IN_PROGRESS', 'COMPLETED', 'FAILED_RETRYABLE', 'RECONCILIATION_REQUIRED', 'FAILED_FINAL', 'EXPIRED')),
    request_fingerprint VARCHAR(64) NOT NULL CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    format VARCHAR(8) NOT NULL CHECK (format IN ('PDF', 'DOCX')),
    expected_checksum VARCHAR(64) CHECK (expected_checksum IS NULL OR expected_checksum ~ '^[0-9a-f]{64}$'),
    actual_checksum VARCHAR(64) CHECK (actual_checksum IS NULL OR actual_checksum ~ '^[0-9a-f]{64}$'),
    size_bytes BIGINT CHECK (size_bytes IS NULL OR size_bytes BETWEEN 1 AND 10485760),
    source_bucket VARCHAR(255),
    source_key VARCHAR(1024),
    source_version_id VARCHAR(1024),
    selected_attempt_id UUID,
    selected_attempt_state VARCHAR(32) GENERATED ALWAYS AS
        (CASE WHEN selected_attempt_id IS NOT NULL THEN 'SELECTED' ELSE NULL END) STORED,
    generation BIGINT NOT NULL DEFAULT 0 CHECK (generation >= 0),
    lease_token UUID,
    lease_until TIMESTAMPTZ,
    expires_at TIMESTAMPTZ NOT NULL,
    next_reconcile_at TIMESTAMPTZ,
    failure_code VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_storage_source CHECK (
        (operation_type = 'UPLOAD' AND source_bucket IS NULL AND source_key IS NULL AND source_version_id IS NULL)
        OR
        (operation_type = 'PROMOTION' AND source_bucket IS NOT NULL AND length(btrim(source_bucket)) > 0
         AND source_key IS NOT NULL AND length(btrim(source_key)) > 0
         AND source_version_id IS NOT NULL
         AND source_version_id !~ '^[[:space:]]*(null)?[[:space:]]*$'
         AND source_version_id !~ '[[:cntrl:]]')
    ),
    CONSTRAINT chk_storage_lease CHECK ((lease_token IS NULL) = (lease_until IS NULL)),
    CONSTRAINT chk_storage_completion CHECK (
        (status = 'COMPLETED' AND selected_attempt_id IS NOT NULL AND actual_checksum IS NOT NULL AND size_bytes IS NOT NULL)
        OR (status <> 'COMPLETED' AND selected_attempt_id IS NULL)
    )
);

CREATE TABLE storage_operation_attempts (
    attempt_id UUID PRIMARY KEY,
    operation_id UUID NOT NULL REFERENCES storage_operations (operation_id) ON DELETE RESTRICT,
    generation BIGINT NOT NULL CHECK (generation >= 0),
    destination_bucket VARCHAR(255) NOT NULL CHECK (length(btrim(destination_bucket)) > 0),
    destination_key VARCHAR(1024) NOT NULL CHECK (length(btrim(destination_key)) > 0),
    state VARCHAR(32) NOT NULL CHECK (state IN ('PREPARED', 'SENDING', 'OBSERVED', 'SELECTED', 'ORPHAN_WATCH', 'CLEANED')),
    observed_version_id VARCHAR(1024) CHECK (observed_version_id IS NULL OR
        (observed_version_id !~ '^[[:space:]]*(null)?[[:space:]]*$' AND observed_version_id !~ '[[:cntrl:]]')),
    observed_size_bytes BIGINT CHECK (observed_size_bytes IS NULL OR observed_size_bytes BETWEEN 1 AND 10485760),
    observed_checksum VARCHAR(64) CHECK (observed_checksum IS NULL OR observed_checksum ~ '^[0-9a-f]{64}$'),
    sent_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    next_cleanup_at TIMESTAMPTZ,
    failure_code VARCHAR(64),
    CONSTRAINT uq_storage_attempt_parent UNIQUE (operation_id, attempt_id),
    CONSTRAINT uq_storage_attempt_parent_state UNIQUE (operation_id, attempt_id, state),
    CONSTRAINT uq_storage_attempt_destination UNIQUE (destination_bucket, destination_key),
    CONSTRAINT chk_storage_selected_metadata CHECK (state <> 'SELECTED' OR
        (observed_version_id IS NOT NULL AND observed_size_bytes IS NOT NULL AND observed_checksum IS NOT NULL))
);

ALTER TABLE storage_operations ADD CONSTRAINT fk_storage_selected_attempt
    FOREIGN KEY (operation_id, selected_attempt_id, selected_attempt_state)
    REFERENCES storage_operation_attempts (operation_id, attempt_id, state) ON DELETE RESTRICT;

CREATE UNIQUE INDEX uq_storage_selected_attempt ON storage_operation_attempts (operation_id) WHERE state = 'SELECTED';
CREATE INDEX idx_storage_owner_history ON storage_operations (owner_id, created_at DESC);
CREATE INDEX idx_storage_reconciliation ON storage_operations (status, next_reconcile_at);
CREATE INDEX idx_storage_cleanup ON storage_operation_attempts (state, next_cleanup_at);
