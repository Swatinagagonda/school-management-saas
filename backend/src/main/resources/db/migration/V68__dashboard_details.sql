-- ==========================================================================
-- V68 -- Admin access, "Dashboard details" (owner, 2026-12-01).
--
-- A choice for each school admin, under a General group: Full school figures,
-- Self collection, or No money figures. Nobody gains or loses access:
--
--   * One new permission, approved by the owner: dashboard:own_collection,
--     "see my own collection" (only the fees this person collected). The
--     school admin role holds it; Admin access decides who uses it.
--   * The dashboard's money (/dashboard/money, /dashboard/class-fees) now
--     needs dashboard:finance, which existed and nothing checked. Every role
--     other than the school admin that could see it before (report:financial)
--     is given dashboard:finance, so the principal, the accountant and any
--     role a school made keep their dashboard exactly as it was.
--   * School admins: "View fees" gave the dashboard's money before, so an
--     admin with View fees on gets Full school figures (DASHBOARD_FULL), and
--     everyone else No money figures (no entry). A new admin starts with No
--     money figures.
-- ==========================================================================

INSERT INTO permissions (code, resource, action, description) VALUES
    ('dashboard:own_collection', 'dashboard', 'own_collection', 'See my own collection: only the fees I collected')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN' AND p.code = 'dashboard:own_collection'
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT rp.role_id, fin.id
FROM role_permissions rp
JOIN permissions rf ON rf.id = rp.permission_id AND rf.code = 'report:financial'
JOIN roles r ON r.id = rp.role_id
CROSS JOIN permissions fin
WHERE fin.code = 'dashboard:finance'
  AND NOT (r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN')
ON CONFLICT DO NOTHING;

-- admin_access has row-level security on: lifted for this one update and put back (as V48 and V66 do).
ALTER TABLE admin_access NO FORCE ROW LEVEL SECURITY;
ALTER TABLE admin_access DISABLE ROW LEVEL SECURITY;

UPDATE admin_access
SET features = (
        SELECT jsonb_agg(DISTINCT n ORDER BY n)
        FROM (SELECT jsonb_array_elements_text(features) AS n UNION ALL SELECT 'DASHBOARD_FULL') AS names
    ),
    updated_at = NOW(),
    updated_by = 'system'
WHERE features @> '["FEES_VIEW"]'::jsonb;

ALTER TABLE admin_access ENABLE ROW LEVEL SECURITY;
ALTER TABLE admin_access FORCE ROW LEVEL SECURITY;
