-- ==========================================================================
-- V14 -- Parent and student portal: account links, roles and permissions.
--
-- Portal phase P1. Schema and roles only: nothing here opens an access path.
-- No endpoint checks a portal:* permission until later phases, and no user
-- holds PARENT or STUDENT until accounts are provisioned. These grants are
-- inert until then, and deliberately so -- the notification fan-out is
-- retargeted (P2) before any parent account can exist, because today every
-- event handler addresses "all parents in the school".
--
-- No new table. A portal login is linked from the person row, exactly as
-- staff.user_id (V7) links a staff login, rather than through a separate
-- account table that would be a second source of truth for who a user is.
--
-- Row-level security needs no change. guardians, students and
-- student_guardian already carry the tenant policy (V6), and new columns on a
-- policed table are policed with it.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- Account links
--
-- Mirrors staff.user_id: nullable, because most guardians and students will
-- never have a login; ON DELETE SET NULL, because removing an account must
-- not remove the person; and a partial unique index, so one login maps to at
-- most one guardian row and at most one student row.
--
-- The indexes are per table, not across them. One user may legitimately be
-- both a member of staff and a guardian -- the teacher whose own child is at
-- the school -- and that person holds one account with both roles rather
-- than a second login under another email.
-- --------------------------------------------------------------------------
ALTER TABLE guardians ADD COLUMN user_id BIGINT;
ALTER TABLE guardians ADD CONSTRAINT fk_guardians_user
    FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL;
CREATE UNIQUE INDEX uq_guardians_user ON guardians (user_id) WHERE user_id IS NOT NULL;

ALTER TABLE students ADD COLUMN user_id BIGINT;
ALTER TABLE students ADD CONSTRAINT fk_students_user
    FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL;
CREATE UNIQUE INDEX uq_students_user ON students (user_id) WHERE user_id IS NOT NULL;


-- --------------------------------------------------------------------------
-- student_guardian.portal_access -- the safeguarding control
--
-- Being linked to a child is not the same as being allowed to read their
-- records. A guardian may be an emergency contact only, or subject to a
-- custody order, and every linked guardian seeing everything would be wrong
-- for exactly the families where it matters most.
--
-- So visibility is granted per child, and it fails closed: DEFAULT FALSE,
-- with no backfill. No portal account exists yet, so false is correct for
-- every existing row, and anything that creates a link without deciding gets
-- the safe answer.
-- --------------------------------------------------------------------------
ALTER TABLE student_guardian
    ADD COLUMN portal_access BOOLEAN NOT NULL DEFAULT FALSE;


-- --------------------------------------------------------------------------
-- Permissions
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('portal:parent',  'portal', 'parent',  'Use the parent portal for linked children'),
    ('portal:student', 'portal', 'student', 'Use the student portal for own records'),
    ('portal:fees',    'portal', 'fees',    'See fees, invoices and payments in the portal'),
    ('portal:manage',  'portal', 'manage',  'Issue, enable and revoke portal access')
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- Roles (deferred by ADR-010; adding one is a data change, not a code change)
-- --------------------------------------------------------------------------
INSERT INTO roles (code, name, description, is_system, created_at, updated_at, created_by, updated_by) VALUES
    ('PARENT',  'Parent',  'Guardian with portal access to linked children.', TRUE, NOW(), NOW(), 'system', 'system'),
    ('STUDENT', 'Student', 'Portal access to their own records.',              TRUE, NOW(), NOW(), 'system', 'system')
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- Grants
--
-- By explicit role code, as V3 does. Three decisions are made here and each is
-- pinned by RolePermissionGuardTest.
--
-- PARENT and STUDENT receive portal permissions ONLY. In particular neither
-- receives notice:read: the staff notice board serves every current notice
-- without filtering by audience, so a portal user holding it would read
-- staff-only notices. The portal has its own audience-filtered query.
--
-- STUDENT does not receive portal:fees. Parents see fees; students do not, in
-- this version. Keeping it a separate permission makes changing that later a
-- single row rather than a code change.
--
-- SCHOOL_ADMIN receives portal:manage, and must be granted it here: V3 gave
-- that role "every permission except platform:manage", but as a one-off
-- INSERT, so a permission added afterwards is not inherited and administrators
-- would otherwise have no way to manage portal access. It does NOT receive
-- portal:parent, portal:student or portal:fees. An administrator has no
-- guardian or student row, and granting them the portal-user permissions
-- would let an admin token through the portal's gate with only the portal's
-- own lookup left to refuse it.
-- --------------------------------------------------------------------------
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'PARENT'
  AND p.code IN ('portal:parent', 'portal:fees')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'STUDENT'
  AND p.code IN ('portal:student')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN'
  AND p.code IN ('portal:manage')
ON CONFLICT DO NOTHING;
