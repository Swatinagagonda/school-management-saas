-- ==========================================================================
-- V9 -- Attendance.
--
-- The highest-volume table in the product: students x school days. A
-- 2,000-student school generates roughly 400,000 rows a year, which is well
-- within PostgreSQL's comfort zone given the indexes below. Partitioning
-- becomes worth considering somewhere around 50 million rows; that is a
-- scaling concern for much later, not a reason to complicate this now.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- attendance_records
--
-- One row per student per day. Deliberately NOT one row per student per
-- period: period-wise attendance (ATT-10) is a v1.1 feature, and modelling
-- for it now would make every MVP query carry a period dimension it has no
-- use for.
-- --------------------------------------------------------------------------
CREATE TABLE attendance_records (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID         NOT NULL,

    school_id       BIGINT       NOT NULL,
    student_id      BIGINT       NOT NULL,

    -- Denormalised from the enrolment, like enrollments.class_id before it.
    -- The register is read far more often than it is written, and every read
    -- is "this section, this month". Joining through enrollments on each one
    -- would be wasted work.
    --
    -- It also preserves history correctly: if a student transfers in March,
    -- their February rows must keep pointing at February's section. Resolving
    -- the section live would silently rewrite the past.
    section_id      BIGINT       NOT NULL,
    session_id      BIGINT       NOT NULL,

    attendance_date DATE         NOT NULL,
    status          VARCHAR(15)  NOT NULL,
    remarks         VARCHAR(255),

    -- Who marked it. Kept for accountability: "the register says my child was
    -- absent" is a conversation that needs an answer.
    marked_by       BIGINT,
    marked_at       TIMESTAMPTZ  NOT NULL,

    created_at      TIMESTAMPTZ  NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ  NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_attendance_records_uuid UNIQUE (uuid),

    -- ATT-4, and the constraint that makes ATT-3 (idempotent marking)
    -- achievable at all. The service upserts against this; the database
    -- guarantees no duplicate even when two teachers submit at the same
    -- instant.
    --
    -- Scoped to the student and date, NOT the section: a student has one
    -- attendance state per day. Including section_id would let a transfer
    -- produce two contradictory rows for one morning.
    CONSTRAINT uq_attendance_student_date
        UNIQUE (school_id, student_id, attendance_date),

    CONSTRAINT fk_attendance_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_attendance_student FOREIGN KEY (student_id)
        REFERENCES students (id) ON DELETE CASCADE,
    CONSTRAINT fk_attendance_section FOREIGN KEY (section_id)
        REFERENCES sections (id) ON DELETE RESTRICT,
    CONSTRAINT fk_attendance_session FOREIGN KEY (session_id)
        REFERENCES academic_sessions (id) ON DELETE CASCADE,
    -- SET NULL, not CASCADE: deleting a staff login must never delete the
    -- register they marked.
    CONSTRAINT fk_attendance_marked_by FOREIGN KEY (marked_by)
        REFERENCES users (id) ON DELETE SET NULL,

    CONSTRAINT ck_attendance_status CHECK (
        status IN ('PRESENT', 'ABSENT', 'LATE', 'HALF_DAY', 'EXCUSED')
    )
);

CREATE INDEX idx_attendance_school ON attendance_records (school_id);

-- The register: one section, one month.
CREATE INDEX idx_attendance_section_date
    ON attendance_records (section_id, attendance_date);

-- A student's own history, newest first.
CREATE INDEX idx_attendance_student_date
    ON attendance_records (student_id, attendance_date DESC);

-- "Which sections are still unmarked today?" scans by date across the school.
CREATE INDEX idx_attendance_school_date
    ON attendance_records (school_id, attendance_date);


-- --------------------------------------------------------------------------
-- attendance_settings
--
-- Exactly one row per school. Which days the school actually operates varies
-- by country and by school: a Friday-Saturday weekend is normal in parts of
-- the region this product targets, so a hardcoded Saturday-Sunday assumption
-- would be wrong out of the box for many customers.
-- --------------------------------------------------------------------------
CREATE TABLE attendance_settings (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                   UUID        NOT NULL,

    school_id              BIGINT      NOT NULL,

    -- ISO-8601 weekday numbers, 1 = Monday .. 7 = Sunday. Stored as a small
    -- int array rather than seven booleans so adding a day is data, not DDL.
    working_days           SMALLINT[]  NOT NULL DEFAULT '{1,2,3,4,5,6}',

    -- Below this, a student is flagged as short of attendance. Advisory only:
    -- nothing is blocked on it, because the consequences of low attendance
    -- are a school policy matter, not something software should enforce.
    minimum_percentage     NUMERIC(5,2) NOT NULL DEFAULT 75.00,

    -- ATT-8. The notification itself arrives with the communication module;
    -- this is the switch it will read.
    notify_guardian_on_absence BOOLEAN NOT NULL DEFAULT FALSE,

    -- Whether an administrator may mark a non-working day or holiday anyway
    -- (ATT-5's "unless overridden"). Off by default: the common case is that
    -- marking a Sunday is a mistake.
    allow_holiday_override BOOLEAN     NOT NULL DEFAULT FALSE,

    created_at             TIMESTAMPTZ NOT NULL,
    created_by             VARCHAR(100),
    updated_at             TIMESTAMPTZ NOT NULL,
    updated_by             VARCHAR(100),
    version                BIGINT      NOT NULL DEFAULT 0,

    CONSTRAINT uq_attendance_settings_uuid UNIQUE (uuid),
    -- One settings row per school, enforced rather than assumed.
    CONSTRAINT uq_attendance_settings_school UNIQUE (school_id),

    CONSTRAINT fk_attendance_settings_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,

    CONSTRAINT ck_attendance_settings_percentage
        CHECK (minimum_percentage >= 0 AND minimum_percentage <= 100),
    CONSTRAINT ck_attendance_settings_working_days
        CHECK (cardinality(working_days) BETWEEN 1 AND 7)
);

CREATE INDEX idx_attendance_settings_school ON attendance_settings (school_id);


-- --------------------------------------------------------------------------
-- holidays  (ATT-5)
--
-- campus_id is nullable and means "whole school" when NULL. A multi-campus
-- school can close one campus for a local event without declaring a holiday
-- everywhere.
-- --------------------------------------------------------------------------
CREATE TABLE holidays (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid          UUID         NOT NULL,

    school_id     BIGINT       NOT NULL,
    campus_id     BIGINT,

    holiday_date  DATE         NOT NULL,
    name          VARCHAR(150) NOT NULL,
    holiday_type  VARCHAR(20)  NOT NULL DEFAULT 'PUBLIC',

    created_at    TIMESTAMPTZ  NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ  NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_holidays_uuid UNIQUE (uuid),

    CONSTRAINT fk_holidays_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_holidays_campus FOREIGN KEY (campus_id)
        REFERENCES campuses (id) ON DELETE CASCADE,

    CONSTRAINT ck_holidays_type CHECK (
        holiday_type IN ('PUBLIC', 'RELIGIOUS', 'SCHOOL', 'EMERGENCY')
    )
);

CREATE INDEX idx_holidays_school ON holidays (school_id);
CREATE INDEX idx_holidays_school_date ON holidays (school_id, holiday_date);

-- One declaration per date per scope. Two partial indexes rather than one
-- constraint, because NULL campus_id means "whole school" and NULLs do not
-- compare equal in a plain UNIQUE -- the same school-wide holiday could
-- otherwise be declared any number of times.
CREATE UNIQUE INDEX uq_holidays_school_wide
    ON holidays (school_id, holiday_date) WHERE campus_id IS NULL;
CREATE UNIQUE INDEX uq_holidays_per_campus
    ON holidays (school_id, campus_id, holiday_date) WHERE campus_id IS NOT NULL;


-- ==========================================================================
-- Row-level security: the same four steps every tenant table gets.
-- ==========================================================================
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY[
        'attendance_records', 'attendance_settings', 'holidays'
    ]
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', tenant_table);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', tenant_table);

        EXECUTE format($policy$
            CREATE POLICY tenant_isolation ON %I
                USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
                WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
        $policy$, tenant_table);
    END LOOP;
END $$;
