-- ==========================================================================
-- V78 -- Optional fees: who takes them (owner, 2026-12-07, Fee setup step 4).
--
-- A fee head of type OPTIONAL (transport, a trip, a club) was never billed:
-- nothing said which students take it. This is that list, per school year.
-- A student on it is billed the optional item with the class's other fees,
-- at the amount and as often as the class fee list says; nobody else is.
--
-- New table only; nothing existing changes. The school wall (tenant_isolation)
-- as on every school table, and the campus limit through the student, as on
-- student_concessions (V73).
-- ==========================================================================

CREATE TABLE student_optional_fees (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid         UUID         NOT NULL,
    school_id    BIGINT       NOT NULL,
    student_id   BIGINT       NOT NULL,
    session_id   BIGINT       NOT NULL,
    fee_head_id  BIGINT       NOT NULL,

    created_at   TIMESTAMPTZ  NOT NULL,
    created_by   VARCHAR(100),
    updated_at   TIMESTAMPTZ  NOT NULL,
    updated_by   VARCHAR(100),
    version      BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_student_optional_fees_uuid UNIQUE (uuid),
    -- Once per student, school year and fee: never billed twice for the same choice.
    CONSTRAINT uq_student_optional_fees_choice UNIQUE (school_id, student_id, session_id, fee_head_id),
    CONSTRAINT fk_student_optional_fees_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_optional_fees_student FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_optional_fees_session FOREIGN KEY (session_id) REFERENCES academic_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_optional_fees_head FOREIGN KEY (fee_head_id) REFERENCES fee_heads (id)
);

CREATE INDEX idx_student_optional_fees_school ON student_optional_fees (school_id);
CREATE INDEX idx_student_optional_fees_head ON student_optional_fees (session_id, fee_head_id);
CREATE INDEX idx_student_optional_fees_student ON student_optional_fees (student_id);

ALTER TABLE student_optional_fees ENABLE ROW LEVEL SECURITY;
ALTER TABLE student_optional_fees FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON student_optional_fees
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

-- An admin of one campus sees and changes only their campus's students' choices.
CREATE POLICY campus_limit ON student_optional_fees AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_optional_fees.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_optional_fees.student_id));
