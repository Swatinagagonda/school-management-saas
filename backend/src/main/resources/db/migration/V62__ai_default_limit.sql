-- ==========================================================================
-- V62 -- AI: a new school starts with 3000 requests a month, not 300
-- (owner, 2026-11-28). 300 is too few for a school of thousands of students.
-- Only the starting value changes: a limit a school has already saved stays.
-- ==========================================================================

ALTER TABLE ai_settings ALTER COLUMN monthly_limit SET DEFAULT 3000;
