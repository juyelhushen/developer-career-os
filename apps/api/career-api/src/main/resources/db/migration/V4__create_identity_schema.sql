CREATE TABLE identity_users
(
    id                UUID PRIMARY KEY      DEFAULT gen_random_uuid(),

    email             VARCHAR(320) NOT NULL,

    normalized_email  VARCHAR(320) NOT NULL,

    status            VARCHAR(30)  NOT NULL,

    email_verified_at TIMESTAMPTZ,

    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_identity_users_normalized_email
        UNIQUE (normalized_email),

    CONSTRAINT chk_identity_users_normalized_email
        CHECK (normalized_email = LOWER(BTRIM(email))),

    CONSTRAINT chk_identity_users_status
        CHECK (status IN (
                          'PENDING_VERIFICATION',
                          'ACTIVE',
                          'DISABLED'
            )),

    CONSTRAINT chk_identity_users_verification_status
        CHECK (
            (status = 'PENDING_VERIFICATION'
                AND email_verified_at IS NULL)
                OR
            (status = 'ACTIVE'
                AND email_verified_at IS NOT NULL)
                OR
            status = 'DISABLED'
            )
);

CREATE TABLE user_credentials
(
    user_id               UUID PRIMARY KEY,

    password_hash         VARCHAR(255) NOT NULL,

    password_changed_at   TIMESTAMPTZ,

    failed_login_attempts INTEGER      NOT NULL DEFAULT 0,

    locked_until          TIMESTAMPTZ,

    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_user_credentials_identity_user
        FOREIGN KEY (user_id)
            REFERENCES identity_users (id)
            ON DELETE CASCADE,

    CONSTRAINT chk_user_credentials_failed_attempts
        CHECK (failed_login_attempts >= 0)
);

CREATE TABLE identity_roles
(
    role_code   VARCHAR(30) PRIMARY KEY,

    description VARCHAR(255) NOT NULL,

    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO identity_roles (role_code, description)
VALUES ('USER', 'Standard Career OS user'),
       ('ADMIN', 'Career OS platform administrator');

CREATE TABLE identity_user_roles
(
    user_id     UUID        NOT NULL,

    role_code   VARCHAR(30) NOT NULL,

    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_identity_user_roles
        PRIMARY KEY (user_id, role_code),

    CONSTRAINT fk_identity_user_roles_user
        FOREIGN KEY (user_id)
            REFERENCES identity_users (id)
            ON DELETE CASCADE,

    CONSTRAINT fk_identity_user_roles_role
        FOREIGN KEY (role_code)
            REFERENCES identity_roles (role_code)
            ON DELETE RESTRICT
);


CREATE TABLE refresh_tokens
(
    id                   UUID PRIMARY KEY      DEFAULT gen_random_uuid(),

    user_id              UUID         NOT NULL,

    token_hash           VARCHAR(128) NOT NULL,

    family_id            UUID         NOT NULL,

    expires_at           TIMESTAMPTZ  NOT NULL,

    created_at           TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    last_used_at         TIMESTAMPTZ,

    revoked_at           TIMESTAMPTZ,

    replaced_by_token_id UUID,

    CONSTRAINT uk_refresh_tokens_token_hash
        UNIQUE (token_hash),

    CONSTRAINT fk_refresh_tokens_user
        FOREIGN KEY (user_id)
            REFERENCES identity_users (id)
            ON DELETE CASCADE,

    CONSTRAINT fk_refresh_tokens_replaced_by
        FOREIGN KEY (replaced_by_token_id)
            REFERENCES refresh_tokens (id)
            ON DELETE SET NULL,

    CONSTRAINT chk_refresh_tokens_expiration
        CHECK (expires_at > created_at)
);

CREATE INDEX idx_refresh_tokens_user_id
    ON refresh_tokens (user_id);

CREATE INDEX idx_refresh_tokens_family_id
    ON refresh_tokens (family_id);
);


CREATE TABLE email_verification_tokens
(
    id          UUID PRIMARY KEY      DEFAULT gen_random_uuid(),

    user_id     UUID         NOT NULL,

    token_hash  VARCHAR(128) NOT NULL,

    expires_at  TIMESTAMPTZ  NOT NULL,

    consumed_at TIMESTAMPTZ,

    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_email_verification_token_hash
        UNIQUE (token_hash),

    CONSTRAINT fk_email_verification_tokens_user
        FOREIGN KEY (user_id)
            REFERENCES identity_users (id)
            ON DELETE CASCADE,

    CONSTRAINT chk_email_verification_token_expiration
        CHECK (expires_at > created_at)
);

CREATE INDEX idx_email_verification_tokens_user_id
    ON email_verification_tokens (user_id);


CREATE TABLE password_reset_tokens
(
    id          UUID PRIMARY KEY      DEFAULT gen_random_uuid(),

    user_id     UUID         NOT NULL,

    token_hash  VARCHAR(128) NOT NULL,

    expires_at  TIMESTAMPTZ  NOT NULL,

    consumed_at TIMESTAMPTZ,

    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_password_reset_token_hash
        UNIQUE (token_hash),

    CONSTRAINT fk_password_reset_tokens_user
        FOREIGN KEY (user_id)
            REFERENCES identity_users (id)
            ON DELETE CASCADE,

    CONSTRAINT chk_password_reset_token_expiration
        CHECK (expires_at > created_at)
);

CREATE INDEX idx_password_reset_tokens_user_id
    ON password_reset_tokens (user_id);