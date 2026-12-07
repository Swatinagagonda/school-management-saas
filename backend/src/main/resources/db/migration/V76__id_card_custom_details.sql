-- ==========================================================================
-- V76 -- a school's own ID card details (owner, 2026-12-06): up to three
-- details the school names itself (for example House, Bus route), each for
-- student cards, staff cards or both, and the value typed for each person.
--
-- At most three per school, kept by the database: a detail's position can
-- only be 1, 2 or 3, and a school can use each position once.
--
-- A value is at most 40 characters, never blank, and never a 12-digit number
-- (with or without spaces or dashes): an Aadhaar number must never reach a
-- card. The app checks the same before saving.
--
-- Deleting a detail deletes its values; deleting a student or a member of
-- staff for good deletes theirs (archived people keep them). A value always
-- belongs to the same school as its detail.
--
-- Walled off per school like every other school table (V5): row-level
-- security with the tenant_isolation policy. The app's database role
-- (school_app) is given its rights by V5's default privileges.
-- ==========================================================================

CREATE TABLE id_card_custom_fields (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid        UUID         NOT NULL,
    school_id   BIGINT       NOT NULL,
    label       VARCHAR(20)  NOT NULL,
    applies_to  VARCHAR(10)  NOT NULL,
    position    SMALLINT     NOT NULL,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_id_card_custom_fields_uuid UNIQUE (uuid),
    CONSTRAINT uq_id_card_custom_fields_position UNIQUE (school_id, position),
    CONSTRAINT uq_id_card_custom_fields_school_id UNIQUE (id, school_id),
    CONSTRAINT fk_id_card_custom_fields_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_id_card_custom_fields_label CHECK (btrim(label) <> ''),
    CONSTRAINT ck_id_card_custom_fields_applies_to CHECK (applies_to IN ('STUDENT', 'STAFF', 'BOTH')),
    CONSTRAINT ck_id_card_custom_fields_position CHECK (position BETWEEN 1 AND 3)
);

-- One detail per label per school, whatever the capitals.
CREATE UNIQUE INDEX uq_id_card_custom_fields_label ON id_card_custom_fields (school_id, lower(btrim(label)));

CREATE TABLE id_card_custom_values (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id   BIGINT       NOT NULL,
    field_id    BIGINT       NOT NULL,
    student_id  BIGINT,
    staff_id    BIGINT,
    value       VARCHAR(40)  NOT NULL,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT fk_id_card_custom_values_field FOREIGN KEY (field_id, school_id)
        REFERENCES id_card_custom_fields (id, school_id) ON DELETE CASCADE,
    CONSTRAINT fk_id_card_custom_values_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_id_card_custom_values_student FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE CASCADE,
    CONSTRAINT fk_id_card_custom_values_staff FOREIGN KEY (staff_id) REFERENCES staff (id) ON DELETE CASCADE,
    CONSTRAINT ck_id_card_custom_values_person CHECK ((student_id IS NULL) <> (staff_id IS NULL)),
    CONSTRAINT ck_id_card_custom_values_value CHECK (btrim(value) <> ''),
    CONSTRAINT ck_id_card_custom_values_no_aadhaar
        CHECK (regexp_replace(value, '[[:space:]-]', '', 'g') !~ '^[0-9]{12}$'),
    CONSTRAINT uq_id_card_custom_values_student UNIQUE (field_id, student_id),
    CONSTRAINT uq_id_card_custom_values_staff UNIQUE (field_id, staff_id)
);

CREATE INDEX idx_id_card_custom_fields_school ON id_card_custom_fields (school_id);
CREATE INDEX idx_id_card_custom_values_school ON id_card_custom_values (school_id);
CREATE INDEX idx_id_card_custom_values_student ON id_card_custom_values (student_id) WHERE student_id IS NOT NULL;
CREATE INDEX idx_id_card_custom_values_staff ON id_card_custom_values (staff_id) WHERE staff_id IS NOT NULL;

ALTER TABLE id_card_custom_fields ENABLE ROW LEVEL SECURITY;
ALTER TABLE id_card_custom_fields FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON id_card_custom_fields
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

ALTER TABLE id_card_custom_values ENABLE ROW LEVEL SECURITY;
ALTER TABLE id_card_custom_values FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON id_card_custom_values
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
