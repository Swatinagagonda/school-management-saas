-- ==========================================================================
-- V40: each school's own ID card design (owner, 2026-10-30): brand colour,
-- logo corner, which details print, and who last changed it.
--
-- Its own column, not a key in schools.settings: the School profile form
-- saves the whole settings document, and would wipe a design kept inside it.
-- Null means the default design (Classic, navy).
-- ==========================================================================

ALTER TABLE schools ADD COLUMN id_card_design JSONB;
