-- ============================================================================
-- V46: Homework is for teachers and families only (owner, 2026-11-06).
--
-- V45 gave the admin and principal homework:read and homework:delete. The
-- owner changed the plan before it shipped: they get no homework at all. V45
-- has already run on development databases, so this takes those grants back
-- rather than editing V45. homework:delete is removed altogether: only the
-- teacher who posted a homework may delete it, which needs homework:post.
-- ============================================================================

DELETE FROM role_permissions rp
USING roles r, permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND r.school_id IS NULL
  AND r.code IN ('SCHOOL_ADMIN', 'PRINCIPAL')
  AND p.code = 'homework:read';

DELETE FROM role_permissions rp
USING permissions p
WHERE rp.permission_id = p.id
  AND p.code = 'homework:delete';

DELETE FROM permissions WHERE code = 'homework:delete';
