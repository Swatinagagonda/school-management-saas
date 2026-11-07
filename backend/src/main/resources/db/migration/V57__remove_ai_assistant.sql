-- ==========================================================================
-- V57 -- The AI assistant is removed from this product (owner, 2026-11-07).
--
-- V50 and V51 stay as they were; this undoes only the AI parts of V50:
-- the AI settings and usage log tables, and the ai:configure permission with
-- its role grants. The class teacher's remark table from V51 stays: the
-- remark is kept as a plain feature. "AI" is also taken out of every plan's
-- feature switches (added by V53).
-- ==========================================================================

DROP TABLE IF EXISTS ai_usage;
DROP TABLE IF EXISTS ai_settings;

DELETE FROM role_permissions
WHERE permission_id IN (SELECT id FROM permissions WHERE code = 'ai:configure');
DELETE FROM permissions WHERE code = 'ai:configure';

UPDATE plans SET features = features - 'AI';
ALTER TABLE plans ALTER COLUMN features SET DEFAULT '["ONLINE_PAYMENTS", "PARENT_PORTAL"]'::jsonb;
