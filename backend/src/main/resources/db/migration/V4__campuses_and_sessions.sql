-- ==========================================================================
-- V4 -- The first genuinely tenant-scoped tables.
--
--   campuses           a school's physical locations
--   academic_sessions  academic years
--
-- Both carry school_id, and V5 puts row-level security on them. They are the
-- template every business table from Phase 6 onwards follows.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- campuses
-- --------------------------------------------------------------------------
CREATE TABLE campuses (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid       UUID         NOT NULL,

    school_id  BIGINT       NOT NULL,

    name       VARCHAR(120) NOT NULL,
    code       VARCHAR(20)  NOT NULL,
    address    VARCHAR(500),
    city       VARCHAR(100),
    phone      VARCHAR(30),
    email      VARCHAR(255),

    is_primary BOOLEAN      NOT NULL DEFAULT FALSE,
    is_active  BOOLEAN      NOT NULL DEFAULT TRUE,

    created_at TIMESTAMPTZ  NOT NULL,
    created_by VARCHAR(100),
    updated_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(100),
    version    BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_campuses_uuid UNIQUE (uuid),
    CONSTRAINT uq_campuses_school_code UNIQUE (school_id, code),
    CONSTRAINT fk_campuses_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE
);

-- Appears in EVERY query against this table, so indexing it is not optional.
CREATE INDEX idx_campuses_school ON campuses (school_id);

-- Exactly one primary campus per school. Enforced by a partial unique index
-- rather than in a service, because a service check loses under concurrency:
-- two simultaneous requests can both read "no primary exists" and both write.
CREATE UNIQUE INDEX uq_campuses_one_primary
    ON campuses (school_id) WHERE is_primary;


-- --------------------------------------------------------------------------
-- academic_sessions
-- --------------------------------------------------------------------------
CREATE TABLE academic_sessions (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid       UUID         NOT NULL,

    school_id  BIGINT       NOT NULL,

    name       VARCHAR(40)  NOT NULL,
    start_date DATE         NOT NULL,
    end_date   DATE         NOT NULL,
    is_current BOOLEAN      NOT NULL DEFAULT FALSE,

    created_at TIMESTAMPTZ  NOT NULL,
    created_by VARCHAR(100),
    updated_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(100),
    version    BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_academic_sessions_uuid UNIQUE (uuid),
    CONSTRAINT uq_academic_sessions_school_name UNIQUE (school_id, name),
    CONSTRAINT fk_academic_sessions_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_academic_sessions_dates CHECK (end_date > start_date)
);

CREATE INDEX idx_academic_sessions_school ON academic_sessions (school_id);

-- Exactly one current session per school. Same reasoning as the primary
-- campus above.
CREATE UNIQUE INDEX uq_academic_sessions_one_current
    ON academic_sessions (school_id) WHERE is_current;


-- --------------------------------------------------------------------------
-- user_roles.campus_id
--
-- Deferred from V3 because the campuses table did not exist yet. NULL means
-- "all campuses of the school"; a value scopes the role to one campus.
--
-- The primary key has to be rebuilt to include it: without that, a user could
-- not hold the same role at two different campuses.
-- --------------------------------------------------------------------------
ALTER TABLE user_roles ADD COLUMN campus_id BIGINT;

ALTER TABLE user_roles
    ADD CONSTRAINT fk_user_roles_campus FOREIGN KEY (campus_id)
        REFERENCES campuses (id) ON DELETE CASCADE;

ALTER TABLE user_roles DROP CONSTRAINT pk_user_roles;

-- NULL campus_id would make rows non-unique under a plain primary key
-- (NULLs compare distinct), so uniqueness is enforced by two partial indexes.
CREATE UNIQUE INDEX uq_user_roles_all_campuses
    ON user_roles (user_id, role_id) WHERE campus_id IS NULL;
CREATE UNIQUE INDEX uq_user_roles_one_campus
    ON user_roles (user_id, role_id, campus_id) WHERE campus_id IS NOT NULL;

CREATE INDEX idx_user_roles_campus ON user_roles (campus_id);
