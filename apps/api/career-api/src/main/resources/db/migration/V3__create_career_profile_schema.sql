CREATE TABLE career_profiles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(254) NOT NULL,
    phone VARCHAR(20),
    headline VARCHAR(160),
    summary TEXT,
    location VARCHAR(120),
    linkedin_url VARCHAR(2048),
    github_url VARCHAR(2048),
    portfolio_url VARCHAR(2048),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE work_experiences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    career_profile_id UUID NOT NULL,
    company_name VARCHAR(150) NOT NULL,
    job_title VARCHAR(150) NOT NULL,
    employment_type VARCHAR(30),
    location VARCHAR(120),
    start_date DATE NOT NULL,
    end_date DATE,
    currently_working BOOLEAN NOT NULL DEFAULT FALSE,
    description TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_work_experiences_career_profile
        FOREIGN KEY (career_profile_id) REFERENCES career_profiles (id) ON DELETE CASCADE,
    CONSTRAINT chk_work_experiences_employment_type
        CHECK (employment_type IS NULL OR employment_type IN (
            'FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERNSHIP', 'FREELANCE'
        )),
    CONSTRAINT chk_work_experiences_date_range
        CHECK (end_date IS NULL OR end_date >= start_date),
    CONSTRAINT chk_work_experiences_current_end_date
        CHECK (NOT currently_working OR end_date IS NULL),
    CONSTRAINT chk_work_experiences_start_date
        CHECK (start_date <= CURRENT_DATE)
);

CREATE TABLE profile_skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    career_profile_id UUID NOT NULL,
    name VARCHAR(80) NOT NULL,
    normalized_name VARCHAR(80) NOT NULL,
    category VARCHAR(40) NOT NULL,
    proficiency VARCHAR(20) NOT NULL,
    years_of_experience NUMERIC(5,2),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_profile_skills_career_profile
        FOREIGN KEY (career_profile_id) REFERENCES career_profiles (id) ON DELETE CASCADE,
    CONSTRAINT uq_profile_skills_profile_normalized_name
        UNIQUE (career_profile_id, normalized_name),
    CONSTRAINT chk_profile_skills_years_of_experience
        CHECK (years_of_experience IS NULL OR years_of_experience BETWEEN 0 AND 60),
    CONSTRAINT chk_profile_skills_category
        CHECK (category IN (
            'PROGRAMMING_LANGUAGE', 'FRAMEWORK', 'DATABASE', 'CLOUD',
            'DEVOPS', 'MESSAGING', 'TOOL', 'AI_ML', 'OTHER'
        )),
    CONSTRAINT chk_profile_skills_proficiency
        CHECK (proficiency IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT'))
);

CREATE TABLE educations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    career_profile_id UUID NOT NULL,
    institution VARCHAR(200) NOT NULL,
    degree VARCHAR(120) NOT NULL,
    field_of_study VARCHAR(150),
    location VARCHAR(120),
    start_date DATE,
    end_date DATE,
    grade VARCHAR(30),
    grade_scale VARCHAR(30),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_educations_career_profile
        FOREIGN KEY (career_profile_id) REFERENCES career_profiles (id) ON DELETE CASCADE,
    CONSTRAINT chk_educations_date_range
        CHECK (start_date IS NULL OR end_date IS NULL OR end_date >= start_date)
);

CREATE TABLE projects (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    career_profile_id UUID NOT NULL,
    name VARCHAR(150) NOT NULL,
    description TEXT NOT NULL,
    role VARCHAR(120),
    repository_url VARCHAR(2048),
    project_url VARCHAR(2048),
    start_date DATE,
    end_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_projects_career_profile
        FOREIGN KEY (career_profile_id) REFERENCES career_profiles (id) ON DELETE CASCADE,
    CONSTRAINT chk_projects_date_range
        CHECK (start_date IS NULL OR end_date IS NULL OR end_date >= start_date)
);

CREATE TABLE project_technologies (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id UUID NOT NULL,
    technology_name VARCHAR(80) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_project_technologies_project
        FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT uq_project_technologies_project_name
        UNIQUE (project_id, technology_name)
);

CREATE TABLE career_preferences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    career_profile_id UUID NOT NULL UNIQUE,
    experience_level VARCHAR(30),
    work_mode VARCHAR(20),
    minimum_salary NUMERIC(14,2),
    maximum_salary NUMERIC(14,2),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    notice_period_days INTEGER,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_career_preferences_career_profile
        FOREIGN KEY (career_profile_id) REFERENCES career_profiles (id) ON DELETE CASCADE,
    CONSTRAINT chk_career_preferences_experience_level
        CHECK (experience_level IS NULL OR experience_level IN (
            'ENTRY_LEVEL', 'SDE_I', 'SDE_II', 'SENIOR', 'LEAD', 'MANAGER'
        )),
    CONSTRAINT chk_career_preferences_work_mode
        CHECK (work_mode IS NULL OR work_mode IN ('ONSITE', 'HYBRID', 'REMOTE', 'ANY')),
    CONSTRAINT chk_career_preferences_minimum_salary
        CHECK (minimum_salary IS NULL OR minimum_salary >= 0),
    CONSTRAINT chk_career_preferences_maximum_salary
        CHECK (maximum_salary IS NULL OR maximum_salary >= 0),
    CONSTRAINT chk_career_preferences_salary_range
        CHECK (
            minimum_salary IS NULL
            OR maximum_salary IS NULL
            OR maximum_salary >= minimum_salary
        ),
    CONSTRAINT chk_career_preferences_notice_period
        CHECK (notice_period_days IS NULL OR notice_period_days >= 0)
);

CREATE TABLE preference_roles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    career_preference_id UUID NOT NULL,
    role VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_preference_roles_career_preference
        FOREIGN KEY (career_preference_id) REFERENCES career_preferences (id) ON DELETE CASCADE,
    CONSTRAINT uq_preference_roles_preference_role
        UNIQUE (career_preference_id, role)
);

CREATE TABLE preference_locations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    career_preference_id UUID NOT NULL,
    location VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_preference_locations_career_preference
        FOREIGN KEY (career_preference_id) REFERENCES career_preferences (id) ON DELETE CASCADE,
    CONSTRAINT uq_preference_locations_preference_location
        UNIQUE (career_preference_id, location)
);

CREATE INDEX idx_work_experiences_career_profile_id ON work_experiences (career_profile_id);
CREATE INDEX idx_educations_career_profile_id ON educations (career_profile_id);
CREATE INDEX idx_projects_career_profile_id ON projects (career_profile_id);
CREATE INDEX idx_profile_skills_career_profile_id ON profile_skills (career_profile_id);
CREATE INDEX idx_project_technologies_project_id ON project_technologies (project_id);
CREATE INDEX idx_career_preferences_career_profile_id ON career_preferences (career_profile_id);
CREATE INDEX idx_preference_roles_career_preference_id ON preference_roles (career_preference_id);
CREATE INDEX idx_preference_locations_career_preference_id ON preference_locations (career_preference_id);