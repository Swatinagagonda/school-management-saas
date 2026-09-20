-- ==========================================================================
-- V6 -- Students and their guardians.
--
--   students          the people the whole product exists to serve
--   guardians         parents and other responsible adults
--   student_guardian  who is responsible for whom, and in what capacity
--
-- Class and section assignment is NOT here. Enrolment links a student to a
-- section for an academic session, and sections do not exist until the
-- academics migration. Creating an enrolments table now would mean a foreign
-- key to a table that does not exist, so it arrives with classes and sections.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- students
-- --------------------------------------------------------------------------
CREATE TABLE students (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid             UUID         NOT NULL,

    school_id        BIGINT       NOT NULL,
    campus_id        BIGINT,

    -- Human-readable, unique per school, generated from number_sequences.
    -- Printed on ID cards and fee vouchers, so it must never be reused.
    admission_number VARCHAR(30)  NOT NULL,

    first_name       VARCHAR(80)  NOT NULL,
    last_name        VARCHAR(80)  NOT NULL,
    date_of_birth    DATE         NOT NULL,
    gender           VARCHAR(10)  NOT NULL,

    blood_group      VARCHAR(5),
    nationality      VARCHAR(60),
    religion         VARCHAR(60),
    photo_url        VARCHAR(500),

    phone            VARCHAR(30),
    email            VARCHAR(255),
    address          VARCHAR(500),
    city             VARCHAR(100),

    admission_date   DATE         NOT NULL,
    status           VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',

    -- Soft delete. A student with fee or attendance history is never removed;
    -- the row stays and drops out of every list via a partial index.
    deleted_at       TIMESTAMPTZ,

    created_at       TIMESTAMPTZ  NOT NULL,
    created_by       VARCHAR(100),
    updated_at       TIMESTAMPTZ  NOT NULL,
    updated_by       VARCHAR(100),
    version          BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_students_uuid UNIQUE (uuid),
    CONSTRAINT uq_students_admission_number UNIQUE (school_id, admission_number),

    CONSTRAINT fk_students_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    -- RESTRICT, not CASCADE: deleting a campus must never silently delete its
    -- students. The service deactivates campuses rather than removing them.
    CONSTRAINT fk_students_campus FOREIGN KEY (campus_id)
        REFERENCES campuses (id) ON DELETE RESTRICT,

    CONSTRAINT ck_students_gender CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    CONSTRAINT ck_students_status CHECK (
        status IN ('ACTIVE', 'INACTIVE', 'GRADUATED', 'TRANSFERRED', 'WITHDRAWN')
    ),
    -- A student born in the future, or admitted before being born, is a data
    -- entry error the database can catch outright.
    CONSTRAINT ck_students_dob_past CHECK (date_of_birth < CURRENT_DATE),
    CONSTRAINT ck_students_admission_after_birth CHECK (admission_date >= date_of_birth)
);

CREATE INDEX idx_students_school ON students (school_id);

-- Partial indexes: every list query excludes soft-deleted rows, so there is
-- no reason for those rows to occupy the index at all.
CREATE INDEX idx_students_school_status ON students (school_id, status)
    WHERE deleted_at IS NULL;
CREATE INDEX idx_students_campus ON students (school_id, campus_id)
    WHERE deleted_at IS NULL;

-- Trigram index for name search. A plain LIKE '%ayesha%' cannot use a B-tree
-- index at all and degrades into a full table scan; this makes the same
-- search index-backed. pg_trgm was enabled in V1 for exactly this.
CREATE INDEX idx_students_name_trgm ON students
    USING GIN ((first_name || ' ' || last_name) gin_trgm_ops);

CREATE INDEX idx_students_admission_number_trgm ON students
    USING GIN (admission_number gin_trgm_ops);


-- --------------------------------------------------------------------------
-- guardians
--
-- A separate table rather than columns on students, because one guardian
-- commonly has several children at the same school. Duplicating a parent per
-- child would mean a phone number change had to be applied several times, and
-- the family fee report would have nothing to group by.
-- --------------------------------------------------------------------------
CREATE TABLE guardians (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID         NOT NULL,

    school_id       BIGINT       NOT NULL,

    first_name      VARCHAR(80)  NOT NULL,
    last_name       VARCHAR(80)  NOT NULL,

    -- NOT NULL: the phone is the primary channel for attendance and fee
    -- alerts. A guardian without one cannot be contacted at all.
    phone           VARCHAR(30)  NOT NULL,
    alternate_phone VARCHAR(30),
    email           VARCHAR(255),

    occupation      VARCHAR(100),
    national_id     VARCHAR(40),
    address         VARCHAR(500),

    deleted_at      TIMESTAMPTZ,

    created_at      TIMESTAMPTZ  NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ  NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_guardians_uuid UNIQUE (uuid),
    CONSTRAINT fk_guardians_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE
);

CREATE INDEX idx_guardians_school ON guardians (school_id);
CREATE INDEX idx_guardians_phone ON guardians (school_id, phone) WHERE deleted_at IS NULL;
CREATE INDEX idx_guardians_name_trgm ON guardians
    USING GIN ((first_name || ' ' || last_name) gin_trgm_ops);


-- --------------------------------------------------------------------------
-- student_guardian
--
-- A join table with attributes: the relationship type and the contact flags
-- belong to the pairing, not to either side. The same man is "Father" to one
-- child and could be "Uncle" to another.
-- --------------------------------------------------------------------------
CREATE TABLE student_guardian (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    school_id            BIGINT      NOT NULL,
    student_id           BIGINT      NOT NULL,
    guardian_id          BIGINT      NOT NULL,

    relationship         VARCHAR(30) NOT NULL,
    is_primary           BOOLEAN     NOT NULL DEFAULT FALSE,
    is_emergency_contact BOOLEAN     NOT NULL DEFAULT FALSE,
    can_pickup           BOOLEAN     NOT NULL DEFAULT TRUE,

    created_at           TIMESTAMPTZ NOT NULL,
    created_by           VARCHAR(100),
    updated_at           TIMESTAMPTZ NOT NULL,
    updated_by           VARCHAR(100),
    version              BIGINT      NOT NULL DEFAULT 0,

    CONSTRAINT uq_student_guardian UNIQUE (student_id, guardian_id),

    CONSTRAINT fk_student_guardian_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_guardian_student FOREIGN KEY (student_id)
        REFERENCES students (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_guardian_guardian FOREIGN KEY (guardian_id)
        REFERENCES guardians (id) ON DELETE CASCADE,

    CONSTRAINT ck_student_guardian_relationship CHECK (
        relationship IN ('FATHER', 'MOTHER', 'GUARDIAN', 'GRANDPARENT', 'SIBLING', 'OTHER')
    )
);

CREATE INDEX idx_student_guardian_school ON student_guardian (school_id);
CREATE INDEX idx_student_guardian_student ON student_guardian (student_id);
CREATE INDEX idx_student_guardian_guardian ON student_guardian (guardian_id);

-- At most one primary guardian per student. A partial unique index rather
-- than a service check, because two staff members editing the same student
-- simultaneously would both read "no primary yet" and both write.
CREATE UNIQUE INDEX uq_student_guardian_one_primary
    ON student_guardian (student_id) WHERE is_primary;


-- ==========================================================================
-- Row-level security.
--
-- Every table above is tenant-scoped, so every one gets the same treatment.
-- number_sequences is included here: it was created in V2 before the policy
-- machinery existed, and it carries school_id, so it belongs under the same
-- rule as everything else.
-- ==========================================================================
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY[
        'students', 'guardians', 'student_guardian', 'number_sequences'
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
