-- ==========================================================================
-- V18 -- The school a student came from.
--
-- Asked on almost every admission form in India, and needed later for the
-- Transfer Certificate. Free text: a school name is not something to pick
-- from a list we do not have.
-- ==========================================================================

ALTER TABLE students ADD COLUMN previous_school VARCHAR(200);
