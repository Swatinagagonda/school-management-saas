-- ==========================================================================
-- V50 -- AI assistant, phase 1 (owner, 2026-11-07).
--
-- ai_settings: one row per school, made on first save. Off until a school
-- switches it on; a monthly request limit. No row means "off, 300".
--
-- ai_usage: one row per request that was sent (or tried) -- who, which
-- feature, which provider and model, how many characters went each way,
-- and how it ended. Never the text itself, never anything about a student.
-- used_on is the school's own date, so "this month" is the school's month.
--
-- ai:configure lets the admin and the principal switch it on, set the limit
-- and read the log. Using a feature needs only that screen's own permission.
-- ==========================================================================

CREATE TABLE ai_settings (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id       BIGINT       NOT NULL,
    enabled         BOOLEAN      NOT NULL DEFAULT FALSE,
    monthly_limit   INTEGER      NOT NULL DEFAULT 300,

    created_at      TIMESTAMPTZ  NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ  NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_ai_settings_school UNIQUE (school_id),
    CONSTRAINT fk_ai_settings_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_ai_settings_limit CHECK (monthly_limit BETWEEN 0 AND 100000)
);

CREATE TABLE ai_usage (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id       BIGINT       NOT NULL,
    user_id         BIGINT,
    user_name       VARCHAR(150),
    feature         VARCHAR(20)  NOT NULL,
    provider        VARCHAR(20)  NOT NULL,
    model           VARCHAR(80),
    chars_sent      INTEGER      NOT NULL DEFAULT 0,
    chars_received  INTEGER      NOT NULL DEFAULT 0,
    outcome         VARCHAR(15)  NOT NULL,
    used_on         DATE         NOT NULL,

    created_at      TIMESTAMPTZ  NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ  NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT fk_ai_usage_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_ai_usage_feature CHECK (feature IN ('NOTICE', 'REMARKS', 'HELP')),
    CONSTRAINT ck_ai_usage_outcome CHECK (outcome IN ('OK', 'FAILED', 'BLOCKED', 'REFUSED'))
);

CREATE INDEX idx_ai_usage_school_day ON ai_usage (school_id, used_on DESC);

ALTER TABLE ai_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_settings FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON ai_settings
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

ALTER TABLE ai_usage ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_usage FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON ai_usage
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

INSERT INTO permissions (code, resource, action, description) VALUES
    ('ai:configure', 'ai', 'configure', 'Switch the AI assistant on or off, set its monthly limit and read its log')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL
  AND r.code IN ('SCHOOL_ADMIN', 'PRINCIPAL')
  AND p.code = 'ai:configure'
ON CONFLICT DO NOTHING;
