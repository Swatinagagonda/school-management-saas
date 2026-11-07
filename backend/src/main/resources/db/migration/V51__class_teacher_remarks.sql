-- ==========================================================================
-- V51 -- The class teacher's remark (owner, 2026-11-07): one per student per
-- exam, written by the section's class teacher (or whoever manages exams),
-- and printed on the marksheet. The AI may suggest one from masked marks;
-- what is stored is only what the teacher saved.
-- ==========================================================================

CREATE TABLE exam_student_remarks (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id       BIGINT        NOT NULL,
    exam_id         BIGINT        NOT NULL,
    student_id      BIGINT        NOT NULL,
    remark          VARCHAR(600)  NOT NULL,
    written_by      VARCHAR(150),

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_exam_student_remarks_one UNIQUE (exam_id, student_id),
    CONSTRAINT fk_exam_student_remarks_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_exam_student_remarks_exam FOREIGN KEY (exam_id) REFERENCES exams (id) ON DELETE CASCADE,
    CONSTRAINT fk_exam_student_remarks_student FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE RESTRICT
);

CREATE INDEX idx_exam_student_remarks_exam ON exam_student_remarks (exam_id);

ALTER TABLE exam_student_remarks ENABLE ROW LEVEL SECURITY;
ALTER TABLE exam_student_remarks FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON exam_student_remarks
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
