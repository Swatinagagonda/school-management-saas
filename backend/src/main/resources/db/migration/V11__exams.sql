-- ==========================================================================
-- V11 -- Exams and results.
--
-- The module a parent judges the school by. Two principles shape it.
--
-- 1. TOTALS, PERCENTAGES AND RANKS ARE NOT STORED. They are derived from
--    exam_results on read. Storing them would mean invalidating every
--    dependent row on each marks edit -- a classic source of a marksheet
--    that disagrees with the marks it was computed from. If it ever becomes
--    a performance problem, a materialised view is the honest answer,
--    because it is refreshable and admits to being a cache.
--
-- 2. RESULTS ARE DRAFT UNTIL PUBLISHED (EXM-8). A teacher mid-entry has a
--    half-finished grid; a parent must never see it. Publication is an
--    explicit, recorded act by someone with marks:publish.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- exams  (EXM-1)
-- --------------------------------------------------------------------------
CREATE TABLE exams (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid          UUID         NOT NULL,

    school_id     BIGINT       NOT NULL,
    session_id    BIGINT       NOT NULL,

    name          VARCHAR(120) NOT NULL,
    exam_type     VARCHAR(20)  NOT NULL DEFAULT 'TEST',

    -- How much this exam contributes to a cumulative report. Carried now so
    -- EXM-10 (term-weighted reports, v1.1) does not need a migration; nothing
    -- in v1.0 reads it beyond displaying it.
    weightage     NUMERIC(5,2) NOT NULL DEFAULT 100.00,

    start_date    DATE         NOT NULL,
    end_date      DATE         NOT NULL,

    status        VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    published_at  TIMESTAMPTZ,
    published_by  BIGINT,

    created_at    TIMESTAMPTZ  NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ  NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_exams_uuid UNIQUE (uuid),
    -- One exam of a given name per session. "Mid-Term" twice in one year is
    -- almost always a mistake, and it makes every report ambiguous.
    CONSTRAINT uq_exams_session_name UNIQUE (school_id, session_id, name),

    CONSTRAINT fk_exams_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_exams_session FOREIGN KEY (session_id)
        REFERENCES academic_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_exams_published_by FOREIGN KEY (published_by)
        REFERENCES users (id) ON DELETE SET NULL,

    CONSTRAINT ck_exams_type CHECK (
        exam_type IN ('TEST', 'QUIZ', 'MIDTERM', 'FINAL', 'PRACTICAL')
    ),
    CONSTRAINT ck_exams_status CHECK (
        status IN ('DRAFT', 'SCHEDULED', 'ONGOING', 'COMPLETED', 'PUBLISHED')
    ),
    CONSTRAINT ck_exams_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_exams_weightage CHECK (weightage >= 0 AND weightage <= 100),

    -- A published exam must carry when it was published. Without this the
    -- two columns could disagree, and "when were results released?" is a
    -- question schools genuinely get asked.
    CONSTRAINT ck_exams_published CHECK (
        status <> 'PUBLISHED' OR published_at IS NOT NULL
    )
);

CREATE INDEX idx_exams_school ON exams (school_id);
CREATE INDEX idx_exams_session ON exams (school_id, session_id, start_date DESC);


-- --------------------------------------------------------------------------
-- exam_schedules  (EXM-2)
--
-- One paper: this exam, this class, this subject. max_marks lives here rather
-- than on class_subjects because an exam can be out of 50 while the
-- curriculum's nominal total is 100.
-- --------------------------------------------------------------------------
CREATE TABLE exam_schedules (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid           UUID         NOT NULL,

    school_id      BIGINT       NOT NULL,
    exam_id        BIGINT       NOT NULL,
    class_id       BIGINT       NOT NULL,
    subject_id     BIGINT       NOT NULL,

    exam_date      DATE         NOT NULL,
    start_time     TIME,
    end_time       TIME,

    max_marks      NUMERIC(6,2) NOT NULL,
    passing_marks  NUMERIC(6,2) NOT NULL,
    room           VARCHAR(60),

    created_at     TIMESTAMPTZ  NOT NULL,
    created_by     VARCHAR(100),
    updated_at     TIMESTAMPTZ  NOT NULL,
    updated_by     VARCHAR(100),
    version        BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_exam_schedules_uuid UNIQUE (uuid),
    -- One paper per subject per class per exam. Two would double-count the
    -- subject in every total.
    CONSTRAINT uq_exam_schedules UNIQUE (school_id, exam_id, class_id, subject_id),

    CONSTRAINT fk_exam_schedules_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_exam_schedules_exam FOREIGN KEY (exam_id)
        REFERENCES exams (id) ON DELETE CASCADE,
    CONSTRAINT fk_exam_schedules_class FOREIGN KEY (class_id)
        REFERENCES school_classes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exam_schedules_subject FOREIGN KEY (subject_id)
        REFERENCES subjects (id) ON DELETE RESTRICT,

    CONSTRAINT ck_exam_schedules_marks CHECK (
        max_marks > 0 AND passing_marks >= 0 AND passing_marks <= max_marks
    ),
    CONSTRAINT ck_exam_schedules_times CHECK (
        start_time IS NULL OR end_time IS NULL OR end_time > start_time
    )
);

CREATE INDEX idx_exam_schedules_school ON exam_schedules (school_id);
CREATE INDEX idx_exam_schedules_exam ON exam_schedules (exam_id);
CREATE INDEX idx_exam_schedules_class ON exam_schedules (class_id, subject_id);


-- --------------------------------------------------------------------------
-- exam_results  (EXM-3, EXM-4)
--
-- One student's mark for one paper.
-- --------------------------------------------------------------------------
CREATE TABLE exam_results (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid              UUID         NOT NULL,

    school_id         BIGINT       NOT NULL,
    exam_schedule_id  BIGINT       NOT NULL,
    student_id        BIGINT       NOT NULL,

    -- NULL when absent. Distinct from 0.00, which means "sat the paper and
    -- scored nothing" -- a different fact about a child, and one that counts
    -- differently in every average.
    marks_obtained    NUMERIC(6,2),
    is_absent         BOOLEAN      NOT NULL DEFAULT FALSE,

    remarks           VARCHAR(255),
    entered_by        BIGINT,
    entered_at        TIMESTAMPTZ  NOT NULL,

    created_at        TIMESTAMPTZ  NOT NULL,
    created_by        VARCHAR(100),
    updated_at        TIMESTAMPTZ  NOT NULL,
    updated_by        VARCHAR(100),
    version           BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_exam_results_uuid UNIQUE (uuid),
    -- One mark per student per paper. This is what makes re-saving a grid
    -- safe: the service upserts against it and a second row is impossible.
    CONSTRAINT uq_exam_results UNIQUE (school_id, exam_schedule_id, student_id),

    CONSTRAINT fk_exam_results_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_exam_results_schedule FOREIGN KEY (exam_schedule_id)
        REFERENCES exam_schedules (id) ON DELETE CASCADE,
    CONSTRAINT fk_exam_results_student FOREIGN KEY (student_id)
        REFERENCES students (id) ON DELETE CASCADE,
    CONSTRAINT fk_exam_results_entered_by FOREIGN KEY (entered_by)
        REFERENCES users (id) ON DELETE SET NULL,

    -- EXM-4, lower bound. The upper bound needs max_marks from the parent
    -- row, which a CHECK cannot reach, so the service enforces it and the
    -- tests assert it.
    CONSTRAINT ck_exam_results_marks CHECK (
        marks_obtained IS NULL OR marks_obtained >= 0
    ),
    -- Absent and a mark are mutually exclusive: a row carrying both is
    -- meaningless and would make every aggregate ambiguous.
    CONSTRAINT ck_exam_results_absent CHECK (
        (is_absent = TRUE AND marks_obtained IS NULL)
        OR (is_absent = FALSE AND marks_obtained IS NOT NULL)
    )
);

CREATE INDEX idx_exam_results_school ON exam_results (school_id);
CREATE INDEX idx_exam_results_schedule ON exam_results (exam_schedule_id);
CREATE INDEX idx_exam_results_student ON exam_results (student_id);


-- --------------------------------------------------------------------------
-- grade_bands  (EXM-6)
--
-- Per school, because grading scales are not universal: an A might start at
-- 80 in one school and 90 in another, and some use GPA points while others
-- only use letters.
-- --------------------------------------------------------------------------
CREATE TABLE grade_bands (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID         NOT NULL,

    school_id       BIGINT       NOT NULL,

    grade           VARCHAR(5)   NOT NULL,
    min_percentage  NUMERIC(5,2) NOT NULL,
    max_percentage  NUMERIC(5,2) NOT NULL,
    grade_point     NUMERIC(4,2),
    remarks         VARCHAR(60),
    is_passing      BOOLEAN      NOT NULL DEFAULT TRUE,

    created_at      TIMESTAMPTZ  NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ  NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_grade_bands_uuid UNIQUE (uuid),
    CONSTRAINT uq_grade_bands_grade UNIQUE (school_id, grade),

    CONSTRAINT fk_grade_bands_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,

    CONSTRAINT ck_grade_bands_range CHECK (
        min_percentage >= 0 AND max_percentage <= 100
        AND max_percentage >= min_percentage
    ),
    CONSTRAINT ck_grade_bands_point CHECK (grade_point IS NULL OR grade_point >= 0)
);

CREATE INDEX idx_grade_bands_school ON grade_bands (school_id);
-- Bands are looked up by "which band contains this percentage?", always
-- ordered from the top down.
CREATE INDEX idx_grade_bands_lookup ON grade_bands (school_id, min_percentage DESC);


-- ==========================================================================
-- Row-level security: the same four steps every tenant table gets.
-- ==========================================================================
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY[
        'exams', 'exam_schedules', 'exam_results', 'grade_bands'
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
