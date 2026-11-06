-- ==========================================================================
-- V45 -- Homework, version 1, step one (owner, 2026-11-06).
--
--   1. homework: what a teacher set for one subject, the text and the day it
--      is due. No grading, no hand-in, no mark-as-done.
--   2. homework_sections: the sections it was set for (one post may go to
--      several sections of the class at once).
--   3. homework_files: up to three attachments, each a PDF or an image of at
--      most 5 MB; the file type is checked from its content on upload.
--   4. Permissions: homework:post (teachers), homework:read (admin, principal,
--      teachers) and homework:delete (admin, principal; audit-logged).
--
-- Families see homework through their existing portal access, for their own
-- child's section only.
-- ==========================================================================

CREATE TABLE homework (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                UUID          NOT NULL,
    school_id           BIGINT        NOT NULL,
    session_id          BIGINT        NOT NULL,
    class_id            BIGINT        NOT NULL,
    subject_id          BIGINT        NOT NULL,
    posted_by_staff_id  BIGINT        NOT NULL,
    body                VARCHAR(4000) NOT NULL,
    due_on              DATE          NOT NULL,

    created_at          TIMESTAMPTZ   NOT NULL,
    created_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ   NOT NULL,
    updated_by          VARCHAR(100),
    version             BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_homework_uuid UNIQUE (uuid),
    CONSTRAINT fk_homework_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_homework_session FOREIGN KEY (session_id) REFERENCES academic_sessions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_homework_class FOREIGN KEY (class_id) REFERENCES school_classes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_homework_subject FOREIGN KEY (subject_id) REFERENCES subjects (id) ON DELETE RESTRICT,
    CONSTRAINT fk_homework_staff FOREIGN KEY (posted_by_staff_id) REFERENCES staff (id) ON DELETE RESTRICT,
    CONSTRAINT ck_homework_body CHECK (body <> '')
);

CREATE INDEX idx_homework_due ON homework (school_id, due_on);
CREATE INDEX idx_homework_staff ON homework (posted_by_staff_id);

CREATE TABLE homework_sections (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id       BIGINT        NOT NULL,
    homework_id     BIGINT        NOT NULL,
    section_id      BIGINT        NOT NULL,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_homework_sections UNIQUE (homework_id, section_id),
    CONSTRAINT fk_homework_sections_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_homework_sections_homework FOREIGN KEY (homework_id) REFERENCES homework (id) ON DELETE CASCADE,
    CONSTRAINT fk_homework_sections_section FOREIGN KEY (section_id) REFERENCES sections (id) ON DELETE RESTRICT
);

CREATE INDEX idx_homework_sections_section ON homework_sections (section_id);

CREATE TABLE homework_files (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,
    school_id       BIGINT        NOT NULL,
    homework_id     BIGINT        NOT NULL,
    storage_key     VARCHAR(255)  NOT NULL,
    file_name       VARCHAR(200)  NOT NULL,
    content_type    VARCHAR(50)   NOT NULL,
    size_bytes      INT           NOT NULL,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_homework_files_uuid UNIQUE (uuid),
    CONSTRAINT fk_homework_files_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_homework_files_homework FOREIGN KEY (homework_id) REFERENCES homework (id) ON DELETE CASCADE,
    CONSTRAINT ck_homework_files_type CHECK (content_type IN ('application/pdf', 'image/jpeg', 'image/png', 'image/webp')),
    CONSTRAINT ck_homework_files_size CHECK (size_bytes > 0 AND size_bytes <= 5242880)
);

CREATE INDEX idx_homework_files_homework ON homework_files (homework_id);


-- --------------------------------------------------------------------------
-- Row-level security: the same four steps every tenant table gets.
-- --------------------------------------------------------------------------
ALTER TABLE homework ENABLE ROW LEVEL SECURITY;
ALTER TABLE homework FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON homework
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

ALTER TABLE homework_sections ENABLE ROW LEVEL SECURITY;
ALTER TABLE homework_sections FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON homework_sections
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

ALTER TABLE homework_files ENABLE ROW LEVEL SECURITY;
ALTER TABLE homework_files FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON homework_files
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);


-- --------------------------------------------------------------------------
-- Permissions (owner, 2026-11-06): teachers post for their own assigned
-- section and subject; the admin and principal see all and may delete, never
-- edit; teachers see their own and, as class teacher, their class's.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('homework:post',   'homework', 'post',   'Post homework for your own class, section and subject'),
    ('homework:read',   'homework', 'read',   'View homework'),
    ('homework:delete', 'homework', 'delete', 'Delete any homework (recorded in the log)')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL
  AND (
      (r.code = 'TEACHER' AND p.code IN ('homework:post', 'homework:read'))
      OR (r.code IN ('SCHOOL_ADMIN', 'PRINCIPAL') AND p.code IN ('homework:read', 'homework:delete'))
  )
ON CONFLICT DO NOTHING;
