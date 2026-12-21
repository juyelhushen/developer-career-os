CREATE TABLE job_applications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES identity_users (id) ON DELETE RESTRICT,
    company_name VARCHAR(150) NOT NULL CHECK (length(btrim(company_name)) > 0),
    job_title VARCHAR(150) NOT NULL CHECK (length(btrim(job_title)) > 0),
    description VARCHAR(20000),
    job_url VARCHAR(2048) CHECK (job_url IS NULL OR job_url ~ '^https?://[^[:space:]/?#]+[^[:space:]]*$'),
    location VARCHAR(120),
    work_mode VARCHAR(20) CHECK (work_mode IS NULL OR work_mode IN ('ONSITE', 'HYBRID', 'REMOTE', 'ANY')),
    employment_type VARCHAR(30) CHECK (employment_type IS NULL OR employment_type IN ('FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERNSHIP', 'FREELANCE')),
    minimum_salary NUMERIC(14,2) CHECK (minimum_salary IS NULL OR minimum_salary >= 0),
    maximum_salary NUMERIC(14,2) CHECK (maximum_salary IS NULL OR maximum_salary >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency ~ '^[A-Z]{3}$'),
    source VARCHAR(200),
    posted_date DATE,
    application_status VARCHAR(30) NOT NULL DEFAULT 'SAVED'
        CHECK (application_status IN ('SAVED', 'APPLIED', 'ASSESSMENT', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN')),
    applied_date DATE,
    notes VARCHAR(10000),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    archived_at TIMESTAMPTZ,
    CONSTRAINT chk_application_salary_range CHECK (minimum_salary IS NULL OR maximum_salary IS NULL OR maximum_salary >= minimum_salary)
);

CREATE TABLE application_status_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL REFERENCES job_applications (id) ON DELETE RESTRICT,
    previous_status VARCHAR(30) CHECK (previous_status IS NULL OR previous_status IN ('SAVED', 'APPLIED', 'ASSESSMENT', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN')),
    new_status VARCHAR(30) NOT NULL CHECK (new_status IN ('SAVED', 'APPLIED', 'ASSESSMENT', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN')),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    note VARCHAR(2000),
    CONSTRAINT chk_history_status_change CHECK (previous_status IS NULL OR previous_status <> new_status)
);

CREATE TABLE interview_rounds (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL REFERENCES job_applications (id) ON DELETE RESTRICT,
    round_name VARCHAR(150) NOT NULL CHECK (length(btrim(round_name)) > 0),
    interview_type VARCHAR(30) NOT NULL CHECK (interview_type IN ('HR', 'TECHNICAL', 'CODING', 'SYSTEM_DESIGN', 'MANAGERIAL', 'BEHAVIORAL', 'OTHER')),
    scheduled_at TIMESTAMPTZ,
    status VARCHAR(20) NOT NULL CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED')),
    interviewer_name VARCHAR(150),
    notes VARCHAR(10000),
    feedback VARCHAR(10000),
    outcome VARCHAR(200),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_interview_schedule CHECK (status <> 'SCHEDULED' OR scheduled_at IS NOT NULL)
);

CREATE INDEX idx_applications_user_updated ON job_applications (user_id, updated_at DESC, id DESC);
CREATE INDEX idx_applications_user_status ON job_applications (user_id, application_status);
CREATE UNIQUE INDEX uq_status_history_initial ON application_status_history (application_id) WHERE previous_status IS NULL;
CREATE INDEX idx_status_history_application_changed ON application_status_history (application_id, changed_at, id);
CREATE INDEX idx_interview_application_schedule ON interview_rounds (application_id, scheduled_at, id);
