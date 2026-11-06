-- ==========================================================================
-- V48 -- Staff documents (owner, 2026-11-07).
--
--   1. document_types gains an audience: each school keeps a Students list
--      (as before) and a Staff list, side by side in Settings › Documents.
--   2. staff_documents: for one staff member, whether a document was
--      received, when, by whom, original or copy, and when an original was
--      returned. The same rules as student_documents.
--   3. staff_document:manage, for the school admin and the principal only.
--
-- Only the record that a document was received: no numbers (never an Aadhaar
-- number) and no scans.
-- ==========================================================================

ALTER TABLE document_types ADD COLUMN audience VARCHAR(10) NOT NULL DEFAULT 'STUDENT';
ALTER TABLE document_types ADD CONSTRAINT ck_document_types_audience CHECK (audience IN ('STUDENT', 'STAFF'));

-- A name is unique within its own list: "Aadhaar card" may be on both.
DROP INDEX uq_document_types_name;
CREATE UNIQUE INDEX uq_document_types_name ON document_types (school_id, audience, lower(name)) WHERE NOT archived;

CREATE TABLE staff_documents (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                UUID          NOT NULL,
    school_id           BIGINT        NOT NULL,
    staff_id            BIGINT        NOT NULL,
    document_type_id    BIGINT        NOT NULL,
    status              VARCHAR(15)   NOT NULL,
    original            BOOLEAN       NOT NULL,
    received_on         DATE          NOT NULL,
    received_by         VARCHAR(150)  NOT NULL,
    returned_on         DATE,
    returned_by         VARCHAR(150),

    created_at          TIMESTAMPTZ   NOT NULL,
    created_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ   NOT NULL,
    updated_by          VARCHAR(100),
    version             BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_staff_documents_uuid UNIQUE (uuid),
    CONSTRAINT uq_staff_documents_one UNIQUE (staff_id, document_type_id),
    CONSTRAINT fk_staff_documents_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_documents_staff FOREIGN KEY (staff_id) REFERENCES staff (id) ON DELETE RESTRICT,
    CONSTRAINT fk_staff_documents_type FOREIGN KEY (document_type_id) REFERENCES document_types (id) ON DELETE RESTRICT,
    CONSTRAINT ck_staff_documents_status CHECK (status IN ('RECEIVED', 'RETURNED')),
    CONSTRAINT ck_staff_documents_returned CHECK (
        (status = 'RETURNED') = (returned_on IS NOT NULL AND returned_by IS NOT NULL)
    ),
    CONSTRAINT ck_staff_documents_return_original CHECK (status <> 'RETURNED' OR original)
);

CREATE INDEX idx_staff_documents_staff ON staff_documents (staff_id);

ALTER TABLE staff_documents ENABLE ROW LEVEL SECURITY;
ALTER TABLE staff_documents FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON staff_documents
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

-- --------------------------------------------------------------------------
-- Every existing school starts with the owner's six staff documents; new
-- schools get them when they register (TenantBootstrap). document_types has
-- row-level security on, so it is lifted for this one insert and put back.
-- --------------------------------------------------------------------------
ALTER TABLE document_types NO FORCE ROW LEVEL SECURITY;
ALTER TABLE document_types DISABLE ROW LEVEL SECURITY;

INSERT INTO document_types (uuid, school_id, name, display_order, audience, created_at, updated_at)
SELECT gen_random_uuid(), s.id, d.name, d.ord, 'STAFF', now(), now()
FROM schools s
CROSS JOIN (VALUES
    ('Aadhaar card', 1),
    ('PAN card', 2),
    ('Educational certificates', 3),
    ('Experience or relieving letter', 4),
    ('Bank passbook copy', 5),
    ('Passport photos', 6)
) AS d(name, ord);

ALTER TABLE document_types ENABLE ROW LEVEL SECURITY;
ALTER TABLE document_types FORCE ROW LEVEL SECURITY;

-- --------------------------------------------------------------------------
-- Staff documents are personal: only the school admin and the principal.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('staff_document:manage', 'staff_document', 'manage', 'See and record the documents a staff member handed in')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL
  AND r.code IN ('SCHOOL_ADMIN', 'PRINCIPAL')
  AND p.code = 'staff_document:manage'
ON CONFLICT DO NOTHING;
