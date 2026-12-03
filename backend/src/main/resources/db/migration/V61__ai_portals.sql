-- ==========================================================================
-- V61 -- AI for three portals: Teacher, Principal, Student (owner, 2026-11-28).
--
-- ai_settings: one row per school, made on first save. No row means
-- "off, simulated, 300 a month, student helper off".
--   enabled            the teacher and principal tools; off by default
--   mode               SIMULATED (sample answers, nothing leaves the server)
--                      or ANTHROPIC (the school's own key)
--   api_key_enc        the school's key, encrypted by SecretBox; never shown
--                      again, only its last 4 characters
--   student_helper_on  the student study helper; off by default
--
-- ai_usage: one row per request: the portal, the feature, how it ended and
-- the school's date. Never the user, never any text, never student data.
--
-- No new permission: the school admin manages it with school:configure.
-- "AI" is switched on for the STANDARD and PREMIUM plans.
-- ==========================================================================

CREATE TABLE ai_settings (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id          BIGINT       NOT NULL,
    enabled            BOOLEAN      NOT NULL DEFAULT FALSE,
    mode               VARCHAR(12)  NOT NULL DEFAULT 'SIMULATED',
    api_key_enc        VARCHAR(600),
    api_key_last4      VARCHAR(4),
    student_helper_on  BOOLEAN      NOT NULL DEFAULT FALSE,
    monthly_limit      INTEGER      NOT NULL DEFAULT 300,

    created_at         TIMESTAMPTZ  NOT NULL,
    created_by         VARCHAR(100),
    updated_at         TIMESTAMPTZ  NOT NULL,
    updated_by         VARCHAR(100),
    version            BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_ai_settings_school UNIQUE (school_id),
    CONSTRAINT fk_ai_settings_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_ai_settings_mode CHECK (mode IN ('SIMULATED', 'ANTHROPIC')),
    CONSTRAINT ck_ai_settings_key CHECK (mode = 'SIMULATED' OR api_key_enc IS NOT NULL),
    CONSTRAINT ck_ai_settings_limit CHECK (monthly_limit BETWEEN 0 AND 100000)
);

CREATE TABLE ai_usage (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id   BIGINT       NOT NULL,
    portal      VARCHAR(12)  NOT NULL,
    feature     VARCHAR(24)  NOT NULL,
    outcome     VARCHAR(10)  NOT NULL,
    simulated   BOOLEAN      NOT NULL,
    used_on     DATE         NOT NULL,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT fk_ai_usage_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_ai_usage_portal CHECK (portal IN ('TEACHER', 'PRINCIPAL', 'STUDENT')),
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

UPDATE plans SET features = features || '["AI"]'::jsonb
WHERE code IN ('STANDARD', 'PREMIUM') AND NOT features ? 'AI';
