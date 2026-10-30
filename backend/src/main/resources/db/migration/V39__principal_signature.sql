-- ==========================================================================
-- V39: the principal's signature, printed on student ID cards (owner
-- decision 2026-10-30). Stored like the logo: a storage key, never the file.
-- ==========================================================================

ALTER TABLE schools ADD COLUMN signature_url VARCHAR(500);
