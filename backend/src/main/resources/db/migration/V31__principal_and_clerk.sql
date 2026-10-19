-- ==========================================================================
-- V31 -- Two more system roles: PRINCIPAL and OFFICE_CLERK.
--
-- Both are shaped by what they must NOT do, which is the harder half:
--
--   PRINCIPAL      sees everything in the school and enters nothing. The one
--                  exception is correcting a published mark, which is a head
--                  teacher's job and is append-only audited (V27).
--
--   OFFICE_CLERK   admits and edits students, and posts notices. No money,
--                  no settings, no staff records.
--
-- Neither gets a settings, user, role or platform permission. A test
-- (RoleBoundaryTest) proves that over HTTP as well as in this table, because
-- a grant that is merely absent today is one careless migration from being
-- present tomorrow.
--
-- NOT granted to PRINCIPAL, deliberately:
--
--   * Leave approval and admission approval. The owner asked for both; there
--     is nothing to approve. "Leave" is an attendance status and a payroll
--     rule, not an application, and admission is immediate rather than
--     requested. Both are scheduled as their own workflows; when they exist
--     they bring their own permissions and this role is revisited.
--
--   * dashboard:admin. It carries subscription, trial and setup data, which
--     is settings by another name. The principal's view is composed from the
--     read permissions below, plus dashboard:principal.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- Two dashboard permissions, matching the dashboard:admin|teacher|finance
-- pattern already in use, so which view a person sees stays a permission
-- rather than a role name read in application code.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('dashboard:principal', 'dashboard', 'principal', 'View the principal monitoring dashboard'),
    ('dashboard:clerk',     'dashboard', 'clerk',     'View the office clerk dashboard')
ON CONFLICT (code) DO NOTHING;


-- --------------------------------------------------------------------------
-- The roles.
-- --------------------------------------------------------------------------
INSERT INTO roles (code, name, description, is_system, created_at, updated_at, created_by, updated_by) VALUES
    ('PRINCIPAL',    'Principal',    'Sees all school data; approves loans and mark corrections. No data entry, no settings.', TRUE, NOW(), NOW(), 'system', 'system'),
    ('OFFICE_CLERK', 'Office Clerk', 'Admissions, student records and notices. No finance, no settings.',                      TRUE, NOW(), NOW(), 'system', 'system')
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- PRINCIPAL: read everything, change almost nothing.
--
-- marks:correct is the single exception to "no data entry". Correcting a
-- result a family has already been shown is a head's decision, and V27 makes
-- every correction an append-only record of who changed what, from what, to
-- what, and why.
--
-- loan:approve is the only true approval in the system today.
-- --------------------------------------------------------------------------
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'PRINCIPAL'
  AND p.code IN (
      -- People
      'student:read', 'staff:read',
      -- Academics
      'academics:read', 'attendance:read', 'result:read', 'timetable:read',
      -- Money, read-only
      'invoice:read', 'payroll:read',
      -- Everything else they watch
      'notice:read', 'staff_attendance:read',
      -- Reporting
      'report:academic', 'report:financial',
      -- The two approvals
      'loan:approve', 'marks:correct',
      -- Their view
      'dashboard:principal'
  )
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- OFFICE_CLERK: the front desk.
--
-- academics:read is needed to choose a class and section while admitting;
-- it grants no change to either. portal:manage is deliberately absent (owner
-- decision): creating a parent's login is portal account administration, and
-- admitting a child does not imply it.
-- --------------------------------------------------------------------------
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'OFFICE_CLERK'
  AND p.code IN (
      'student:read', 'student:create', 'student:update',
      'academics:read',
      'notice:read', 'notice:manage',
      'dashboard:clerk'
  )
ON CONFLICT DO NOTHING;


-- ==========================================================================
-- ADDING A PERMISSION LATER? DECIDE IT FOR EVERY SYSTEM ROLE.
--
-- SCHOOL_ADMIN's grant in V3 is a wildcard (`p.code <> 'platform:manage'`),
-- so it absorbs anything new on its own. Every other system role is an
-- explicit list, and a new permission silently misses all of them.
--
-- `RoleBoundaryTest.everyPermissionIsDecidedForEverySystemRole` fails the
-- build when a permission exists that the test's matrix does not mention, so
-- the decision cannot be postponed by forgetting it. Add the permission to
-- that matrix -- granting it or recording that it is withheld -- in the same
-- change that creates it.
-- ==========================================================================
