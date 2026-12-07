-- ==========================================================================
-- V79 -- Fee payment plans (owner, 2026-12-07, Fee setup steps 5 and 6).
--
-- A class fee list may hold yearly amounts. The year is then billed by the
-- student's plan: Monthly (a set number of billing months), Two terms (two
-- due dates the school sets) or Yearly once; or an own plan typed in for one
-- family (amounts and due dates). Every existing list stays "per charge" and
-- is billed exactly as before: the new column defaults to false.
--
-- New columns default so nothing existing changes; new tables carry the
-- school wall (tenant_isolation) and the campus limit through the student,
-- as student_concessions (V73) and student_optional_fees (V78).
-- ==========================================================================

-- The school's plans: which are allowed, the default, the billing months, the
-- two term due dates. Comma-separated plan names, as the app writes them.
ALTER TABLE fee_settings
    ADD COLUMN allowed_plans  VARCHAR(60) NOT NULL DEFAULT 'MONTHLY,TWO_TERMS,YEARLY',
    ADD COLUMN default_plan   VARCHAR(20) NOT NULL DEFAULT 'MONTHLY',
    ADD COLUMN billing_months SMALLINT    NOT NULL DEFAULT 12,
    ADD COLUMN term1_due      DATE,
    ADD COLUMN term2_due      DATE,
    ADD CONSTRAINT ck_fee_settings_default_plan CHECK (default_plan IN ('MONTHLY', 'TWO_TERMS', 'YEARLY')),
    ADD CONSTRAINT ck_fee_settings_billing_months CHECK (billing_months BETWEEN 1 AND 12),
    ADD CONSTRAINT ck_fee_settings_terms CHECK (term1_due IS NULL OR term2_due IS NULL OR term1_due < term2_due);

-- A class fee list whose amounts are for the whole year. False: per charge, as before.
ALTER TABLE fee_structures
    ADD COLUMN amounts_yearly BOOLEAN NOT NULL DEFAULT FALSE;

-- Each student's plan for a school year. No row: the school's default plan.
CREATE TABLE student_fee_plans (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid        UUID         NOT NULL,
    school_id   BIGINT       NOT NULL,
    student_id  BIGINT       NOT NULL,
    session_id  BIGINT       NOT NULL,
    plan        VARCHAR(20)  NOT NULL,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_student_fee_plans_uuid UNIQUE (uuid),
    CONSTRAINT uq_student_fee_plans_student UNIQUE (school_id, student_id, session_id),
    CONSTRAINT uq_student_fee_plans_id_school UNIQUE (id, school_id),
    CONSTRAINT fk_student_fee_plans_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_fee_plans_student FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_fee_plans_session FOREIGN KEY (session_id) REFERENCES academic_sessions (id) ON DELETE CASCADE,
    CONSTRAINT ck_student_fee_plans_plan CHECK (plan IN ('MONTHLY', 'TWO_TERMS', 'YEARLY', 'OWN'))
);

-- An own plan's parts (step 6): what is due when, as shares of the year's total.
CREATE TABLE student_fee_plan_parts (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id   BIGINT        NOT NULL,
    plan_id     BIGINT        NOT NULL,
    part_no     SMALLINT      NOT NULL,
    amount      NUMERIC(12,2) NOT NULL,
    due_date    DATE          NOT NULL,

    created_at  TIMESTAMPTZ   NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ   NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT fk_student_fee_plan_parts_plan FOREIGN KEY (plan_id, school_id)
        REFERENCES student_fee_plans (id, school_id) ON DELETE CASCADE,
    CONSTRAINT fk_student_fee_plan_parts_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT uq_student_fee_plan_parts_no UNIQUE (plan_id, part_no),
    CONSTRAINT ck_student_fee_plan_parts_amount CHECK (amount > 0),
    CONSTRAINT ck_student_fee_plan_parts_no CHECK (part_no BETWEEN 1 AND 12)
);

CREATE INDEX idx_student_fee_plans_school ON student_fee_plans (school_id);
CREATE INDEX idx_student_fee_plans_student ON student_fee_plans (student_id);
CREATE INDEX idx_student_fee_plan_parts_school ON student_fee_plan_parts (school_id);

ALTER TABLE student_fee_plans ENABLE ROW LEVEL SECURITY;
ALTER TABLE student_fee_plans FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON student_fee_plans
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
CREATE POLICY campus_limit ON student_fee_plans AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_fee_plans.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_fee_plans.student_id));

ALTER TABLE student_fee_plan_parts ENABLE ROW LEVEL SECURITY;
ALTER TABLE student_fee_plan_parts FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON student_fee_plan_parts
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
CREATE POLICY campus_limit ON student_fee_plan_parts AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM student_fee_plans p WHERE p.id = student_fee_plan_parts.plan_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM student_fee_plans p WHERE p.id = student_fee_plan_parts.plan_id));
