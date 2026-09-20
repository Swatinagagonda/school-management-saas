-- ==========================================================================
-- V8 -- Academic structure, and the two relationships that were waiting on it.
--
--   school_classes       grades: "Grade 1", "Year 7"
--   sections             divisions within a class: "A", "B"
--   subjects             the catalogue: Mathematics, Physics
--   class_subjects       which subjects a class studies in a session
--   enrollments          student -> section, for a session   (deferred from V6)
--   teacher_assignments  teacher -> section + subject        (deferred from V7)
--
-- Almost everything downstream hangs off these: attendance is taken per
-- section, fees are structured per class, exams are scheduled per class and
-- subject, and the timetable is a grid of section x period.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- school_classes
--
-- Named school_classes, not classes: CLASS is a reserved word in several
-- SQL dialects, and a table you have to quote forever is a table nobody
-- enjoys querying.
-- --------------------------------------------------------------------------
CREATE TABLE school_classes (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid          UUID         NOT NULL,

    school_id     BIGINT       NOT NULL,
    campus_id     BIGINT,

    name          VARCHAR(60)  NOT NULL,

    -- Ordinal position: 1 for Grade 1, 12 for Grade 12. Sorting by name puts
    -- "Grade 10" before "Grade 2", and promotion needs to know what comes next.
    numeric_level INTEGER      NOT NULL,
    display_order INTEGER      NOT NULL DEFAULT 0,

    deleted_at    TIMESTAMPTZ,

    created_at    TIMESTAMPTZ  NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ  NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_school_classes_uuid UNIQUE (uuid),
    CONSTRAINT fk_school_classes_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_school_classes_campus FOREIGN KEY (campus_id)
        REFERENCES campuses (id) ON DELETE RESTRICT,
    CONSTRAINT ck_school_classes_level CHECK (numeric_level BETWEEN -5 AND 20)
);

CREATE INDEX idx_school_classes_school ON school_classes (school_id);

-- Unique per campus, not per school: a chain can legitimately run "Grade 1"
-- at several campuses. A partial index because campus_id is nullable and
-- NULLs compare distinct.
CREATE UNIQUE INDEX uq_school_classes_campus_name
    ON school_classes (school_id, campus_id, name)
    WHERE deleted_at IS NULL AND campus_id IS NOT NULL;
CREATE UNIQUE INDEX uq_school_classes_name
    ON school_classes (school_id, name)
    WHERE deleted_at IS NULL AND campus_id IS NULL;


-- --------------------------------------------------------------------------
-- sections
-- --------------------------------------------------------------------------
CREATE TABLE sections (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid             UUID         NOT NULL,

    school_id        BIGINT       NOT NULL,
    class_id         BIGINT       NOT NULL,

    name             VARCHAR(30)  NOT NULL,

    -- Enforced on enrolment. NULL means no limit, rather than a sentinel like
    -- 0 that would silently reject every student.
    capacity         INTEGER,

    -- The teacher responsible for this section's register and reports.
    class_teacher_id BIGINT,

    deleted_at       TIMESTAMPTZ,

    created_at       TIMESTAMPTZ  NOT NULL,
    created_by       VARCHAR(100),
    updated_at       TIMESTAMPTZ  NOT NULL,
    updated_by       VARCHAR(100),
    version          BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_sections_uuid UNIQUE (uuid),
    CONSTRAINT fk_sections_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_sections_class FOREIGN KEY (class_id)
        REFERENCES school_classes (id) ON DELETE CASCADE,
    -- SET NULL: a teacher leaving must not delete the section their students
    -- are sitting in.
    CONSTRAINT fk_sections_class_teacher FOREIGN KEY (class_teacher_id)
        REFERENCES staff (id) ON DELETE SET NULL,
    CONSTRAINT ck_sections_capacity CHECK (capacity IS NULL OR capacity > 0)
);

CREATE INDEX idx_sections_school ON sections (school_id);
CREATE INDEX idx_sections_class ON sections (class_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_sections_class_teacher ON sections (class_teacher_id);

CREATE UNIQUE INDEX uq_sections_class_name
    ON sections (school_id, class_id, name) WHERE deleted_at IS NULL;


-- --------------------------------------------------------------------------
-- subjects
-- --------------------------------------------------------------------------
CREATE TABLE subjects (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid         UUID         NOT NULL,

    school_id    BIGINT       NOT NULL,

    name         VARCHAR(100) NOT NULL,
    code         VARCHAR(20)  NOT NULL,
    subject_type VARCHAR(20)  NOT NULL DEFAULT 'CORE',

    deleted_at   TIMESTAMPTZ,

    created_at   TIMESTAMPTZ  NOT NULL,
    created_by   VARCHAR(100),
    updated_at   TIMESTAMPTZ  NOT NULL,
    updated_by   VARCHAR(100),
    version      BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_subjects_uuid UNIQUE (uuid),
    CONSTRAINT fk_subjects_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_subjects_type CHECK (subject_type IN ('CORE', 'ELECTIVE', 'ACTIVITY'))
);

CREATE INDEX idx_subjects_school ON subjects (school_id);
CREATE UNIQUE INDEX uq_subjects_code ON subjects (school_id, code) WHERE deleted_at IS NULL;


-- --------------------------------------------------------------------------
-- class_subjects
--
-- A join table with attributes: max and passing marks belong to the pairing.
-- Mathematics may be out of 100 in Grade 10 and out of 50 in Grade 1, and the
-- exam module reads these when scheduling papers.
--
-- Scoped to a session, because a curriculum changes between years and last
-- year's marks must keep meaning what they meant then.
-- --------------------------------------------------------------------------
CREATE TABLE class_subjects (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    school_id     BIGINT       NOT NULL,
    class_id      BIGINT       NOT NULL,
    subject_id    BIGINT       NOT NULL,
    session_id    BIGINT       NOT NULL,

    max_marks     INTEGER      NOT NULL DEFAULT 100,
    passing_marks INTEGER      NOT NULL DEFAULT 33,
    is_elective   BOOLEAN      NOT NULL DEFAULT FALSE,

    created_at    TIMESTAMPTZ  NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ  NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_class_subjects UNIQUE (school_id, class_id, subject_id, session_id),
    CONSTRAINT fk_class_subjects_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_class_subjects_class FOREIGN KEY (class_id)
        REFERENCES school_classes (id) ON DELETE CASCADE,
    CONSTRAINT fk_class_subjects_subject FOREIGN KEY (subject_id)
        REFERENCES subjects (id) ON DELETE CASCADE,
    CONSTRAINT fk_class_subjects_session FOREIGN KEY (session_id)
        REFERENCES academic_sessions (id) ON DELETE CASCADE,

    CONSTRAINT ck_class_subjects_marks CHECK (max_marks > 0 AND passing_marks >= 0),
    -- A paper you cannot pass is a data entry error the database can catch.
    CONSTRAINT ck_class_subjects_passing CHECK (passing_marks <= max_marks)
);

CREATE INDEX idx_class_subjects_school ON class_subjects (school_id);
CREATE INDEX idx_class_subjects_class_session ON class_subjects (class_id, session_id);
CREATE INDEX idx_class_subjects_subject ON class_subjects (subject_id);


-- --------------------------------------------------------------------------
-- enrollments   (deferred from V6)
--
-- Places a student in a section for a session. Attendance, fees and results
-- all resolve through this row, so it is the single answer to "which class is
-- this child in?".
-- --------------------------------------------------------------------------
CREATE TABLE enrollments (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid        UUID         NOT NULL,

    school_id   BIGINT       NOT NULL,
    student_id  BIGINT       NOT NULL,
    session_id  BIGINT       NOT NULL,
    class_id    BIGINT       NOT NULL,
    section_id  BIGINT       NOT NULL,

    roll_number VARCHAR(20),
    enrolled_on DATE         NOT NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'ENROLLED',

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_enrollments_uuid UNIQUE (uuid),

    -- ONE section per student per session. This is the constraint that makes
    -- "which class is this child in?" have exactly one answer. Without it,
    -- attendance could be taken for the same child in two registers.
    CONSTRAINT uq_enrollments_student_session UNIQUE (school_id, student_id, session_id),

    CONSTRAINT fk_enrollments_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_enrollments_student FOREIGN KEY (student_id)
        REFERENCES students (id) ON DELETE CASCADE,
    CONSTRAINT fk_enrollments_session FOREIGN KEY (session_id)
        REFERENCES academic_sessions (id) ON DELETE CASCADE,
    -- RESTRICT: a class or section with enrolled students cannot be removed.
    CONSTRAINT fk_enrollments_class FOREIGN KEY (class_id)
        REFERENCES school_classes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_enrollments_section FOREIGN KEY (section_id)
        REFERENCES sections (id) ON DELETE RESTRICT,

    CONSTRAINT ck_enrollments_status CHECK (
        status IN ('ENROLLED', 'TRANSFERRED_OUT', 'COMPLETED', 'WITHDRAWN')
    )
);

CREATE INDEX idx_enrollments_school ON enrollments (school_id);
CREATE INDEX idx_enrollments_section_session ON enrollments (section_id, session_id);
CREATE INDEX idx_enrollments_student ON enrollments (student_id);
CREATE INDEX idx_enrollments_class_session ON enrollments (class_id, session_id);

-- Roll numbers are unique within a section for a session, when set at all.
CREATE UNIQUE INDEX uq_enrollments_roll_number
    ON enrollments (school_id, section_id, session_id, roll_number)
    WHERE roll_number IS NOT NULL;


-- --------------------------------------------------------------------------
-- teacher_assignments   (deferred from V7)
--
-- Who teaches what, where. Phase 9 reads this to decide which registers a
-- teacher may mark, so it is an authorisation input, not just a timetable aid.
-- --------------------------------------------------------------------------
CREATE TABLE teacher_assignments (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid       UUID        NOT NULL,

    school_id  BIGINT      NOT NULL,
    staff_id   BIGINT      NOT NULL,
    section_id BIGINT      NOT NULL,
    subject_id BIGINT      NOT NULL,
    session_id BIGINT      NOT NULL,

    created_at TIMESTAMPTZ NOT NULL,
    created_by VARCHAR(100),
    updated_at TIMESTAMPTZ NOT NULL,
    updated_by VARCHAR(100),
    version    BIGINT      NOT NULL DEFAULT 0,

    CONSTRAINT uq_teacher_assignments_uuid UNIQUE (uuid),
    CONSTRAINT uq_teacher_assignment
        UNIQUE (school_id, staff_id, section_id, subject_id, session_id),

    CONSTRAINT fk_teacher_assignments_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_teacher_assignments_staff FOREIGN KEY (staff_id)
        REFERENCES staff (id) ON DELETE CASCADE,
    CONSTRAINT fk_teacher_assignments_section FOREIGN KEY (section_id)
        REFERENCES sections (id) ON DELETE CASCADE,
    CONSTRAINT fk_teacher_assignments_subject FOREIGN KEY (subject_id)
        REFERENCES subjects (id) ON DELETE CASCADE,
    CONSTRAINT fk_teacher_assignments_session FOREIGN KEY (session_id)
        REFERENCES academic_sessions (id) ON DELETE CASCADE
);

CREATE INDEX idx_teacher_assignments_school ON teacher_assignments (school_id);
-- Queried on every attendance and marks request to answer "may this teacher
-- touch this register?", so it is indexed for exactly that lookup.
CREATE INDEX idx_teacher_assignments_staff_session
    ON teacher_assignments (staff_id, session_id);
CREATE INDEX idx_teacher_assignments_section ON teacher_assignments (section_id);

-- One teacher per subject per section per session. Two teachers marking the
-- same register produces conflicting attendance nobody can reconcile.
CREATE UNIQUE INDEX uq_teacher_assignment_subject_slot
    ON teacher_assignments (school_id, section_id, subject_id, session_id);


-- ==========================================================================
-- Row-level security: the same four steps every tenant table gets.
-- ==========================================================================
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY[
        'school_classes', 'sections', 'subjects',
        'class_subjects', 'enrollments', 'teacher_assignments'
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
