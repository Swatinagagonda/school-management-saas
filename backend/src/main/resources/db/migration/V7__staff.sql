-- ==========================================================================
-- V7 -- Staff: teachers, accountants and everyone else the school employs.
--
-- teacher_assignments is NOT here. An assignment links a teacher to a
-- section and a subject for a session, and neither sections nor subjects
-- exist until the academics migration. It arrives with them, and Phase 9
-- uses it to decide which classes a teacher may mark attendance for.
-- ==========================================================================

CREATE TABLE staff (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid              UUID          NOT NULL,

    school_id         BIGINT        NOT NULL,
    campus_id         BIGINT,

    -- Human-readable, unique per school, generated from number_sequences.
    -- Appears on payroll and experience certificates, so it is never reused.
    employee_number   VARCHAR(30)   NOT NULL,

    first_name        VARCHAR(80)   NOT NULL,
    last_name         VARCHAR(80)   NOT NULL,
    date_of_birth     DATE,
    gender            VARCHAR(10)   NOT NULL,

    -- NOT NULL: a school must be able to reach its staff. Unlike a student,
    -- an employee always has their own contact number.
    phone             VARCHAR(30)   NOT NULL,
    email             VARCHAR(255),
    address           VARCHAR(500),
    city              VARCHAR(100),
    photo_url         VARCHAR(500),

    designation       VARCHAR(100)  NOT NULL,
    department        VARCHAR(100),
    staff_type        VARCHAR(20)   NOT NULL,

    joining_date      DATE          NOT NULL,
    qualification     VARCHAR(200),
    experience_years  INTEGER,

    -- NUMERIC, never a float. Payroll that drifts by a paisa per run is
    -- indistinguishable from fraud to an auditor.
    basic_salary      NUMERIC(12,2),

    status            VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',

    -- Optional login. Many staff never sign in; those who do get exactly one
    -- account, enforced by the unique index below.
    user_id           BIGINT,

    deleted_at        TIMESTAMPTZ,

    created_at        TIMESTAMPTZ   NOT NULL,
    created_by        VARCHAR(100),
    updated_at        TIMESTAMPTZ   NOT NULL,
    updated_by        VARCHAR(100),
    version           BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_staff_uuid UNIQUE (uuid),
    CONSTRAINT uq_staff_employee_number UNIQUE (school_id, employee_number),

    CONSTRAINT fk_staff_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    -- RESTRICT: deleting a campus must never silently delete its staff.
    CONSTRAINT fk_staff_campus FOREIGN KEY (campus_id)
        REFERENCES campuses (id) ON DELETE RESTRICT,
    -- SET NULL: removing a login should detach the account, not erase the
    -- employment record it was attached to.
    CONSTRAINT fk_staff_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE SET NULL,

    CONSTRAINT ck_staff_gender CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    CONSTRAINT ck_staff_type CHECK (staff_type IN ('TEACHING', 'NON_TEACHING', 'ADMIN')),
    CONSTRAINT ck_staff_status CHECK (
        status IN ('ACTIVE', 'ON_LEAVE', 'RESIGNED', 'TERMINATED', 'SUSPENDED')
    ),
    CONSTRAINT ck_staff_dob_past CHECK (date_of_birth IS NULL OR date_of_birth < CURRENT_DATE),
    CONSTRAINT ck_staff_joined_after_birth CHECK (
        date_of_birth IS NULL OR joining_date >= date_of_birth
    ),
    CONSTRAINT ck_staff_experience CHECK (experience_years IS NULL OR experience_years >= 0),
    CONSTRAINT ck_staff_salary CHECK (basic_salary IS NULL OR basic_salary >= 0)
);

CREATE INDEX idx_staff_school ON staff (school_id);

CREATE INDEX idx_staff_school_status ON staff (school_id, status) WHERE deleted_at IS NULL;
CREATE INDEX idx_staff_school_type ON staff (school_id, staff_type) WHERE deleted_at IS NULL;
CREATE INDEX idx_staff_campus ON staff (school_id, campus_id) WHERE deleted_at IS NULL;

-- One staff record per login account. Two employment records sharing a login
-- would make "who is signed in?" ambiguous the moment payroll or attendance
-- needs to attribute an action.
CREATE UNIQUE INDEX uq_staff_user ON staff (user_id) WHERE user_id IS NOT NULL;

-- Trigram indexes for search, matching the students module. A leading-wildcard
-- LIKE cannot use a B-tree index at all.
CREATE INDEX idx_staff_name_trgm ON staff
    USING GIN ((first_name || ' ' || last_name) gin_trgm_ops);
CREATE INDEX idx_staff_employee_number_trgm ON staff
    USING GIN (employee_number gin_trgm_ops);


-- ==========================================================================
-- Row-level security. The same four steps every tenant table gets.
-- ==========================================================================
ALTER TABLE staff ENABLE ROW LEVEL SECURITY;
ALTER TABLE staff FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON staff
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
