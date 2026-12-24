-- ==========================================================================
-- V89 -- Staff hiring: "keep on file for future openings" (owner, 2026-12-16).
--
-- DPDP Act, 2023: open applications (Applied, Shortlisted, Interview) with no
-- activity for 12 months are removed automatically, unless the candidate
-- agreed to be kept on file for future openings. That agreement is optional,
-- recorded with when it was given, and can be withdrawn (unticked) at any time.
-- Selected, Offer sent and Joined candidates are never removed by that rule.
--
-- Two new columns; nothing existing changes. The school wall and campus
-- limit on hiring_candidates (V82) apply as before.
-- ==========================================================================

ALTER TABLE hiring_candidates ADD COLUMN keep_on_file    BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE hiring_candidates ADD COLUMN keep_on_file_at TIMESTAMPTZ;

ALTER TABLE hiring_candidates ADD CONSTRAINT ck_hiring_candidates_keep_on_file
    CHECK (keep_on_file = (keep_on_file_at IS NOT NULL));
