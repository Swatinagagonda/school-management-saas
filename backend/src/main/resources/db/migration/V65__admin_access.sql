-- ==========================================================================
-- V65 -- Admin access (owner, 2026-11-30): the principal chooses which
-- features each school admin may use.
--
-- admin_access: one row per school admin account. Which of the features
-- Admissions, Staff, Exams, Reports, Settings, ID cards and AI are switched
-- on, and Fees as a level (NONE, VIEW, COLLECT, SETUP). An admin with no row
-- has only the basics: the dashboard, notices, their own leave, and the
-- read-only student and staff lists. Kept per school by the database.
--
-- Every school admin that exists today gets everything switched on, so
-- nothing changes until the principal changes it.
--
-- Two permissions are new, so ID cards and AI can be switched apart from
-- Settings (both were under school:configure): id_card:design and
-- ai:configure. The school admin holds both.
--
-- role:manage already exists and nothing used it. The principal now holds it
-- (the principal controls admin access) and the school admin no longer does,
-- or an admin could switch features on for themselves.
-- ==========================================================================

INSERT INTO permissions (code, resource, action, description) VALUES
    ('id_card:design', 'id_card', 'design', 'Design how the school''s ID cards look'),
    ('ai:configure',   'ai',      'configure', 'Switch AI on or off for the school, save its key and set its monthly limit')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL
  AND r.code = 'SCHOOL_ADMIN'
  AND p.code IN ('id_card:design', 'ai:configure')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'PRINCIPAL' AND p.code = 'role:manage'
ON CONFLICT DO NOTHING;

DELETE FROM role_permissions
WHERE role_id IN (SELECT id FROM roles WHERE school_id IS NULL AND code = 'SCHOOL_ADMIN')
  AND permission_id IN (SELECT id FROM permissions WHERE code = 'role:manage');

CREATE TABLE admin_access (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id   BIGINT       NOT NULL,
    user_id     BIGINT       NOT NULL,
    fees_level  VARCHAR(8)   NOT NULL DEFAULT 'NONE',
    features    JSONB        NOT NULL DEFAULT '[]'::jsonb,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_admin_access_user UNIQUE (user_id),
    CONSTRAINT fk_admin_access_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_admin_access_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_admin_access_fees CHECK (fees_level IN ('NONE', 'VIEW', 'COLLECT', 'SETUP')),
    CONSTRAINT ck_admin_access_features CHECK (jsonb_typeof(features) = 'array')
);

CREATE INDEX idx_admin_access_school ON admin_access (school_id);

-- The school admins that exist today keep everything. Before row-level security is on, which would
-- otherwise refuse a row written with no school in view.
INSERT INTO admin_access (school_id, user_id, fees_level, features, created_at, updated_at, created_by, updated_by)
SELECT u.school_id, u.id, 'SETUP',
       '["ADMISSIONS", "STAFF", "EXAMS", "REPORTS", "SETTINGS", "ID_CARDS", "AI"]'::jsonb,
       NOW(), NOW(), 'system', 'system'
FROM users u
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id AND r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN'
WHERE u.school_id IS NOT NULL
ON CONFLICT (user_id) DO NOTHING;

ALTER TABLE admin_access ENABLE ROW LEVEL SECURITY;
ALTER TABLE admin_access FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON admin_access
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
