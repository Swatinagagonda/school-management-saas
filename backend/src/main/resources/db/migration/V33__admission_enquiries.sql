-- ==========================================================================
-- V33 -- Admission enquiries (STEP 2B-c).
--
--   1. admission_enquiries: a family asking about a place, followed by the
--      office from first call to admission or closing.
--
--   2. Two permissions: enquiry:read and enquiry:manage.
--
-- An enquiry becomes ADMITTED only by admitting the child through the normal
-- admission, in the same transaction, which links the student here. The
-- constraints below make "admitted" and "has a student" the same fact, so the
-- list can never claim an admission that did not happen.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- admission_enquiries
--
-- class_id: the class the family wants. SET NULL: a class removed later must
-- not take the family's enquiry with it.
-- visit_on / visit_time: when the family is coming to see the school; the
-- time is optional.
-- closed_reason: why the office stopped following it, e.g. "Chose another
-- school". Cleared when the enquiry is reopened.
-- student_id: the student this enquiry became. One student, one enquiry.
-- --------------------------------------------------------------------------
CREATE TABLE admission_enquiries (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                UUID          NOT NULL,
    school_id           BIGINT        NOT NULL,
    enquiry_number      VARCHAR(30)   NOT NULL,
    status              VARCHAR(15)   NOT NULL DEFAULT 'NEW',
    source              VARCHAR(15)   NOT NULL,

    child_first_name    VARCHAR(80)   NOT NULL,
    child_last_name     VARCHAR(80)   NOT NULL,
    date_of_birth       DATE,
    gender              VARCHAR(10),
    class_id            BIGINT,

    parent_first_name   VARCHAR(80)   NOT NULL,
    parent_last_name    VARCHAR(80)   NOT NULL,
    relationship        VARCHAR(20)   NOT NULL,
    phone               VARCHAR(30)   NOT NULL,
    email               VARCHAR(255),

    notes               VARCHAR(2000),
    visit_on            DATE,
    visit_time          TIME,
    closed_reason       VARCHAR(255),
    student_id          BIGINT,
    status_changed_at   TIMESTAMPTZ   NOT NULL,

    created_at          TIMESTAMPTZ   NOT NULL,
    created_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ   NOT NULL,
    updated_by          VARCHAR(100),
    version             BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_admission_enquiries_uuid UNIQUE (uuid),
    CONSTRAINT uq_admission_enquiries_number UNIQUE (school_id, enquiry_number),
    -- One student comes from at most one enquiry, even under a race.
    CONSTRAINT uq_admission_enquiries_student UNIQUE (student_id),

    CONSTRAINT fk_admission_enquiries_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_admission_enquiries_class FOREIGN KEY (class_id)
        REFERENCES school_classes (id) ON DELETE SET NULL,
    CONSTRAINT fk_admission_enquiries_student FOREIGN KEY (student_id)
        REFERENCES students (id) ON DELETE RESTRICT,

    CONSTRAINT ck_admission_enquiries_status CHECK (
        status IN ('NEW', 'CONTACTED', 'VISIT_BOOKED', 'ADMITTED', 'CLOSED')
    ),
    CONSTRAINT ck_admission_enquiries_source CHECK (
        source IN ('WALK_IN', 'PHONE', 'WEBSITE', 'REFERRAL', 'NEWSPAPER', 'SOCIAL_MEDIA', 'OTHER')
    ),
    CONSTRAINT ck_admission_enquiries_gender CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE', 'OTHER')),
    CONSTRAINT ck_admission_enquiries_relationship CHECK (
        relationship IN ('FATHER', 'MOTHER', 'GUARDIAN', 'GRANDPARENT', 'SIBLING', 'OTHER')
    ),
    CONSTRAINT ck_admission_enquiries_names CHECK (
        child_first_name <> '' AND child_last_name <> '' AND parent_first_name <> '' AND parent_last_name <> ''
    ),
    -- Admitted means a student, and a student means admitted.
    CONSTRAINT ck_admission_enquiries_admitted CHECK ((status = 'ADMITTED') = (student_id IS NOT NULL)),
    -- A booked visit has a date.
    CONSTRAINT ck_admission_enquiries_visit CHECK (status <> 'VISIT_BOOKED' OR visit_on IS NOT NULL),
    -- A closed enquiry says why.
    CONSTRAINT ck_admission_enquiries_closed CHECK (
        status <> 'CLOSED' OR (closed_reason IS NOT NULL AND closed_reason <> '')
    )
);

CREATE INDEX idx_admission_enquiries_status ON admission_enquiries (school_id, status);
CREATE INDEX idx_admission_enquiries_class ON admission_enquiries (class_id) WHERE class_id IS NOT NULL;


-- --------------------------------------------------------------------------
-- Row-level security: the same four steps every tenant table gets.
-- --------------------------------------------------------------------------
ALTER TABLE admission_enquiries ENABLE ROW LEVEL SECURITY;
ALTER TABLE admission_enquiries FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON admission_enquiries
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);


-- --------------------------------------------------------------------------
-- Permissions (owner decision, 2026-10-20): the school admin and the office
-- clerk record and follow enquiries; the principal watches them. Teachers and
-- accountants have no part in admissions.
--
-- Admitting from an enquiry also needs student:create, which both managing
-- roles already hold.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('enquiry:read',   'enquiry', 'read',   'View admission enquiries'),
    ('enquiry:manage', 'enquiry', 'manage', 'Record and follow up admission enquiries')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL
  AND (
      (r.code IN ('SCHOOL_ADMIN', 'OFFICE_CLERK') AND p.code IN ('enquiry:read', 'enquiry:manage'))
      OR (r.code = 'PRINCIPAL' AND p.code = 'enquiry:read')
  )
ON CONFLICT DO NOTHING;
