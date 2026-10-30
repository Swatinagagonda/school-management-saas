-- ==========================================================================
-- V37: student ID cards.
--
-- One child's card needs only student:read, like the child's photo. A whole
-- section's cards at once is a new permission, id_card:bulk.
--
-- Owner decision (2026-10-30): the school admin, the office clerk and the
-- principal print a section's cards. Teachers and accountants do not; the
-- portal roles see neither.
-- ==========================================================================

INSERT INTO permissions (code, resource, action, description) VALUES
    ('id_card:bulk', 'id_card', 'bulk', 'Download ID cards for a whole section')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL
  AND r.code IN ('SCHOOL_ADMIN', 'OFFICE_CLERK', 'PRINCIPAL')
  AND p.code = 'id_card:bulk'
ON CONFLICT DO NOTHING;
