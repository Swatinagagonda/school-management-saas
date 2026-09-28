-- ==========================================================================
-- V17 -- Remove the guardian ID number.
--
-- Owner decision (2026-09-28): the school does not record a parent's ID
-- number, so it is not kept at all. Matching a parent already on file uses
-- the phone number only (idx_guardians_phone_key, V16, stays).
--
-- Dropped rather than left unused: an ID number is personal data, and data a
-- school has no reason to hold is data it should not be holding.
-- ==========================================================================

DROP INDEX IF EXISTS idx_guardians_national_id_key;

ALTER TABLE guardians DROP COLUMN IF EXISTS national_id;
