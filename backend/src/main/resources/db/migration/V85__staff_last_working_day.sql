-- ==========================================================================
-- V85 -- Staff hiring, step H5 (owner, 2026-12-16): the experience certificate.
--
-- Staff records keep their last working day. It is set when someone is marked
-- Resigned or Terminated (the screen asks, with today filled in), and cleared
-- if they come back. Never before their joining date. The certificate prints
-- "from ... to ..." from it, so a former staff member's dates are the record's,
-- never typed on the certificate.
--
-- "Set exactly when they have left" is added NOT VALID: it holds for every row
-- written from now on. Staff who left before this change have no last working
-- day yet; the office adds it from their staff record, and until then their
-- certificate asks for it first.
--
-- Each hiring letter keeps the last working day it printed, so a reprint is the
-- same letter.
--
-- No new table and no new permission. The school wall and the campus limit on
-- staff are unchanged.
-- ==========================================================================

ALTER TABLE staff ADD COLUMN left_on DATE;

ALTER TABLE staff
    ADD CONSTRAINT ck_staff_left_on_after_joining CHECK (left_on IS NULL OR left_on >= joining_date);

ALTER TABLE staff
    ADD CONSTRAINT ck_staff_left_on_when_left CHECK ((status IN ('RESIGNED', 'TERMINATED')) = (left_on IS NOT NULL)) NOT VALID;

ALTER TABLE hiring_letters ADD COLUMN left_on DATE;
