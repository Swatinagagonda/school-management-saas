-- ==========================================================================
-- V27 -- Correcting a mark on a published exam.
--
-- Publishing is terminal: a published exam's marks are read-only, so a
-- missed paper or a wrongly entered mark could never be put right. This adds
-- one narrow, recorded way to do it:
--
--   1. mark_corrections: who changed which mark, when, from what to what, and
--      why. Append-only: the application role may add records but never
--      update or delete one (the intent recorded in V5), so the history of a
--      result a family has already seen cannot be rewritten.
--
--   2. One permission: marks:correct, for SCHOOL_ADMIN only.
--
--   3. A notification type: RESULT_CORRECTED, sent to the same family members
--      who were told when the results were published.
-- ==========================================================================

CREATE TABLE mark_corrections (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL UNIQUE,
    school_id       BIGINT        NOT NULL,

    exam_result_id  BIGINT        NOT NULL,
    exam_id         BIGINT        NOT NULL,
    student_id      BIGINT        NOT NULL,

    -- What it was: a mark, Absent, or nothing entered (both null and not absent).
    old_marks       NUMERIC(6,2),
    old_absent      BOOLEAN       NOT NULL,
    new_marks       NUMERIC(6,2)  NOT NULL,
    reason          VARCHAR(500)  NOT NULL,

    corrected_by    BIGINT        NOT NULL,
    corrected_at    TIMESTAMPTZ   NOT NULL,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT fk_mark_corrections_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_mark_corrections_result FOREIGN KEY (exam_result_id)
        REFERENCES exam_results (id),
    CONSTRAINT fk_mark_corrections_exam FOREIGN KEY (exam_id)
        REFERENCES exams (id),
    CONSTRAINT fk_mark_corrections_student FOREIGN KEY (student_id)
        REFERENCES students (id),
    CONSTRAINT fk_mark_corrections_user FOREIGN KEY (corrected_by)
        REFERENCES users (id),

    CONSTRAINT ck_mark_corrections_reason CHECK (length(trim(reason)) >= 10),
    CONSTRAINT ck_mark_corrections_new CHECK (new_marks >= 0),
    CONSTRAINT ck_mark_corrections_old CHECK (NOT (old_absent AND old_marks IS NOT NULL)),
    -- A correction changes something.
    CONSTRAINT ck_mark_corrections_changes CHECK (old_absent OR old_marks IS NULL OR old_marks <> new_marks)
);

CREATE INDEX idx_mark_corrections_school ON mark_corrections (school_id);
CREATE INDEX idx_mark_corrections_result ON mark_corrections (exam_result_id, corrected_at);
CREATE INDEX idx_mark_corrections_exam ON mark_corrections (exam_id);

ALTER TABLE mark_corrections ENABLE ROW LEVEL SECURITY;
ALTER TABLE mark_corrections FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON mark_corrections
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

-- Append-only for the application (V5's default privileges granted it all four).
REVOKE UPDATE, DELETE ON mark_corrections FROM school_app;


-- --------------------------------------------------------------------------
-- marks:correct, for SCHOOL_ADMIN only.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('marks:correct', 'marks', 'correct', 'Correct a mark on a published exam, with a reason')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN' AND p.code = 'marks:correct'
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- RESULT_CORRECTED notifications.
-- --------------------------------------------------------------------------
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type CHECK (
    type IN ('NOTICE', 'ATTENDANCE_ABSENCE', 'INVOICE_GENERATED',
             'RESULT_PUBLISHED', 'RESULT_CORRECTED', 'ANNOUNCEMENT', 'SYSTEM')
);
