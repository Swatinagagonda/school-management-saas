-- ==========================================================================
-- V77 -- Access by role (owner, 2026-12-06, after the access audit).
--
-- No new permission, no table or column. Three changes:
--
-- 1. The principal has every feature of the school: the Principal role gets
--    every permission except the platform's (platform:manage, the Super
--    Admin's), the parent and student portals' (portal:fees, portal:parent,
--    portal:student), homework (the teachers', owner 2026-11-06), and the
--    other roles' dashboard parts (dashboard:admin, dashboard:teacher,
--    dashboard:clerk, dashboard:own_collection): the principal keeps its own.
--
-- 2. General staff (the Staff role: drivers, cleaners, other non-teaching
--    staff) no longer read students' records. Teachers, the office and the
--    accountant keep theirs.
--
-- 3. Two new switches the principal gives a school admin, "Student attendance"
--    and "Approve leave" (they used to be always on for an admin). Every admin
--    the school has today keeps them: the switches are turned on for them
--    here. An admin added from now on starts with them off.
--
-- admin_access has row-level security on, so it is lifted for this one
-- change and put back (as V66 does).
-- ==========================================================================

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.school_id IS NULL
  AND r.code = 'PRINCIPAL'
  AND p.code NOT IN ('platform:manage', 'portal:fees', 'portal:parent', 'portal:student',
                     'homework:post', 'homework:read',
                     'dashboard:admin', 'dashboard:teacher', 'dashboard:clerk', 'dashboard:own_collection')
  AND NOT EXISTS (SELECT 1 FROM role_permissions x WHERE x.role_id = r.id AND x.permission_id = p.id);

DELETE FROM role_permissions rp
USING roles r, permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND r.school_id IS NULL
  AND r.code = 'STAFF'
  AND p.code = 'student:read';

ALTER TABLE admin_access NO FORCE ROW LEVEL SECURITY;
ALTER TABLE admin_access DISABLE ROW LEVEL SECURITY;

-- Admins with saved switches: the two new ones on as well.
UPDATE admin_access a
SET features = (
        SELECT jsonb_agg(DISTINCT n ORDER BY n)
        FROM (
            SELECT jsonb_array_elements_text(a.features) AS n
            UNION SELECT 'STUDENT_ATTENDANCE'
            UNION SELECT 'APPROVE_LEAVE'
        ) AS names
    ),
    updated_at = NOW(),
    updated_by = 'system';

-- Admins with no switches saved yet: a row with just the two new ones on.
INSERT INTO admin_access (school_id, user_id, features, created_at, created_by, updated_at, updated_by)
SELECT DISTINCT u.school_id, u.id, '["APPROVE_LEAVE", "STUDENT_ATTENDANCE"]'::jsonb, NOW(), 'system', NOW(), 'system'
FROM users u
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id
WHERE r.school_id IS NULL
  AND r.code = 'SCHOOL_ADMIN'
  AND u.school_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM admin_access x WHERE x.user_id = u.id);

ALTER TABLE admin_access ENABLE ROW LEVEL SECURITY;
ALTER TABLE admin_access FORCE ROW LEVEL SECURITY;
