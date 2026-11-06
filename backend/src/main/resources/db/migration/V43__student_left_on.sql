-- ==========================================================================
-- V43: when and why a student left (owner, 2026-11-06). Set when a student is
-- marked Withdrawn, Transferred or Passed out; kept for the Former students
-- list and the transfer certificate. A student is never deleted for leaving.
-- ==========================================================================

ALTER TABLE students ADD COLUMN left_on DATE;
ALTER TABLE students ADD COLUMN leaving_reason VARCHAR(255);

CREATE INDEX idx_students_left_on ON students (school_id, left_on) WHERE left_on IS NOT NULL;
