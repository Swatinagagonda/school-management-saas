-- ==========================================================================
-- V74 -- The campus limit, step 5 of the branch admin plan: the parent
-- messages log (owner, 2026-12-02). Reports, exports, printouts and the top
-- search already read only from tables the campus rule covers (V70-V73);
-- this is the one list it did not reach: the texts sent to families.
--
-- A message about a student follows the student. A message about no student
-- (none is sent today) belongs to no campus, so a branch admin does not see
-- it, the same as people and expenses with no campus.
-- ==========================================================================

CREATE POLICY campus_limit ON message_outbox AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = message_outbox.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = message_outbox.student_id));
