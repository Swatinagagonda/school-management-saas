-- ==========================================================================
-- V26 -- Exam settings (STEP 2F-a): whether marksheets print the position.
--
-- Some schools print each student's position on every marksheet; others,
-- following CBSE guidance, do not. Owner decision: a school setting, off by
-- default. The tabulation sheet and the position-holder list are for staff
-- and always show positions. One row per school; none means the defaults.
-- ==========================================================================

CREATE TABLE exam_settings (
    id                          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id                   BIGINT       NOT NULL,

    show_position_on_marksheet  BOOLEAN      NOT NULL DEFAULT FALSE,

    created_at                  TIMESTAMPTZ  NOT NULL,
    created_by                  VARCHAR(100),
    updated_at                  TIMESTAMPTZ  NOT NULL,
    updated_by                  VARCHAR(100),
    version                     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_exam_settings_school UNIQUE (school_id),
    CONSTRAINT fk_exam_settings_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE
);

-- Row-level security, as every tenant table.
ALTER TABLE exam_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE exam_settings FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON exam_settings
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
