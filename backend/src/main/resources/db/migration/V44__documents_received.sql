-- ==========================================================================
-- V44 -- Documents received (owner, 2026-11-06).
--
--   1. document_types: each school's own list of documents it collects
--      (previous school TC, Aadhaar card, ...), set in Settings.
--   2. student_documents: for one student, whether a document was received,
--      when, by whom, original or copy, and when an original was returned.
--
-- Only the record that a document was received: no document numbers (no
-- Aadhaar numbers) and no scans. A document type that a student record uses
-- is archived, not deleted, so that history stays.
-- ==========================================================================

CREATE TABLE document_types (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,
    school_id       BIGINT        NOT NULL,
    name            VARCHAR(100)  NOT NULL,
    display_order   INT           NOT NULL DEFAULT 0,
    archived        BOOLEAN       NOT NULL DEFAULT FALSE,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_document_types_uuid UNIQUE (uuid),
    CONSTRAINT fk_document_types_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_document_types_name CHECK (name <> '')
);

-- Two documents of the same name in one list would be confusing; archived ones may repeat a name.
CREATE UNIQUE INDEX uq_document_types_name ON document_types (school_id, lower(name)) WHERE NOT archived;

CREATE TABLE student_documents (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                UUID          NOT NULL,
    school_id           BIGINT        NOT NULL,
    student_id          BIGINT        NOT NULL,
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

    CONSTRAINT uq_student_documents_uuid UNIQUE (uuid),
    CONSTRAINT uq_student_documents_one UNIQUE (student_id, document_type_id),
    CONSTRAINT fk_student_documents_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_documents_student FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE RESTRICT,
    CONSTRAINT fk_student_documents_type FOREIGN KEY (document_type_id) REFERENCES document_types (id) ON DELETE RESTRICT,
    CONSTRAINT ck_student_documents_status CHECK (status IN ('RECEIVED', 'RETURNED')),
    -- Returned means an original went back, with the day and who.
    CONSTRAINT ck_student_documents_returned CHECK (
        (status = 'RETURNED') = (returned_on IS NOT NULL AND returned_by IS NOT NULL)
    ),
    CONSTRAINT ck_student_documents_return_original CHECK (status <> 'RETURNED' OR original)
);

CREATE INDEX idx_student_documents_student ON student_documents (student_id);


-- --------------------------------------------------------------------------
-- Every existing school starts with the owner's seven; new schools get the
-- same list when they register (TenantBootstrap). Each school can change it.
-- Before row-level security is switched on, which would refuse these rows.
-- --------------------------------------------------------------------------
INSERT INTO document_types (uuid, school_id, name, display_order, created_at, updated_at)
SELECT gen_random_uuid(), s.id, d.name, d.ord, now(), now()
FROM schools s
CROSS JOIN (VALUES
    ('Previous school TC', 1),
    ('Aadhaar card', 2),
    ('Birth certificate', 3),
    ('Study certificate', 4),
    ('Marks card', 5),
    ('Caste certificate', 6),
    ('Photos', 7)
) AS d(name, ord);


-- --------------------------------------------------------------------------
-- Row-level security: the same four steps every tenant table gets.
-- --------------------------------------------------------------------------
ALTER TABLE document_types ENABLE ROW LEVEL SECURITY;
ALTER TABLE document_types FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON document_types
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

ALTER TABLE student_documents ENABLE ROW LEVEL SECURITY;
ALTER TABLE student_documents FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON student_documents
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
