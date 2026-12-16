-- ==========================================================================
-- V86 -- Student performance (owner, 2026-12-16, step P1).
--
-- Read-only views of students' attendance and published exam results, by
-- role: the principal (and an admin the principal allows) sees the whole
-- school by class; a class teacher their own class; a subject teacher their
-- own subjects in their own classes; a family only their own child (through
-- the portal, with its own access). Facts only: counts and percentages, no
-- ratings or rankings of people. Only published exam results count.
--
-- One new permission, approved by the owner: performance:read. The Principal
-- and Teacher roles hold it (a teacher sees only their own classes and
-- subjects: the server limits that). The School Admin role holds it too, but
-- under a new switch, "Student performance", off for every admin until the
-- principal turns it on (Admin access). No other role gets it.
--
-- No table, no column: everything is worked out from attendance and results
-- already kept, under their own school wall and campus limit.
-- ==========================================================================

INSERT INTO permissions (code, resource, action, description) VALUES
    ('performance:read', 'performance', 'read', 'See students'' attendance and published results by class (read-only)')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code IN ('PRINCIPAL', 'SCHOOL_ADMIN', 'TEACHER')
  AND p.code = 'performance:read'
ON CONFLICT DO NOTHING;
