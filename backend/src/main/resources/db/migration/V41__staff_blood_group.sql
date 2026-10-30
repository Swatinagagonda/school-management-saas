-- ==========================================================================
-- V41: a staff member's blood group, for the staff ID card (owner decision
-- D2, 2026-10-31). Optional, like a student's.
-- ==========================================================================

ALTER TABLE staff ADD COLUMN blood_group VARCHAR(5);
