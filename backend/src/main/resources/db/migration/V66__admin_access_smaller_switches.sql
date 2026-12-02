-- ==========================================================================
-- V66 -- Admin access, smaller switches (owner, 2026-12-01).
--
-- Data only: no table, column or permission changes. Each admin's saved
-- switches (V65: whole features, and Fees as a level) are turned into the
-- new, smaller ones, so every admin keeps exactly the permissions they had:
--
--   Fees VIEW     -> FEES_VIEW
--   Fees COLLECT  -> FEES_VIEW, FEES_COLLECT, FEES_EDIT_PAYMENTS
--   Fees SETUP    -> the above, FEES_SETUP, EXPENSES
--   ADMISSIONS    -> ADMISSIONS, REMOVE_STUDENTS, ENQUIRIES
--   STAFF         -> STAFF_RECORDS, STAFF_ATTENDANCE, STAFF_SALARY
--   EXAMS         -> EXAMS, MARKS, PUBLISH_RESULTS
--   SETTINGS      -> SETTINGS, MESSAGES, TIMETABLE
--   REPORTS, ID_CARDS, AI stay as they are.
--
-- fees_level is no longer read by the app; it is set to NONE everywhere.
-- admin_access has row-level security on, so it is lifted for this one
-- update and put back (as V48 does).
-- ==========================================================================

ALTER TABLE admin_access NO FORCE ROW LEVEL SECURITY;
ALTER TABLE admin_access DISABLE ROW LEVEL SECURITY;

UPDATE admin_access a
SET features = COALESCE((
        SELECT jsonb_agg(DISTINCT n ORDER BY n)
        FROM (
            SELECT CASE
                       WHEN old.f IN ('REPORTS', 'ID_CARDS', 'AI') THEN ARRAY[old.f]
                       WHEN old.f = 'ADMISSIONS' THEN ARRAY['ADMISSIONS', 'REMOVE_STUDENTS', 'ENQUIRIES']
                       WHEN old.f = 'STAFF'      THEN ARRAY['STAFF_RECORDS', 'STAFF_ATTENDANCE', 'STAFF_SALARY']
                       WHEN old.f = 'EXAMS'      THEN ARRAY['EXAMS', 'MARKS', 'PUBLISH_RESULTS']
                       WHEN old.f = 'SETTINGS'   THEN ARRAY['SETTINGS', 'MESSAGES', 'TIMETABLE']
                       ELSE ARRAY[]::TEXT[]
                   END AS names
            FROM jsonb_array_elements_text(a.features) AS old(f)
            UNION ALL
            SELECT CASE a.fees_level
                       WHEN 'VIEW'    THEN ARRAY['FEES_VIEW']
                       WHEN 'COLLECT' THEN ARRAY['FEES_VIEW', 'FEES_COLLECT', 'FEES_EDIT_PAYMENTS']
                       WHEN 'SETUP'   THEN ARRAY['FEES_VIEW', 'FEES_COLLECT', 'FEES_EDIT_PAYMENTS', 'FEES_SETUP', 'EXPENSES']
                       ELSE ARRAY[]::TEXT[]
                   END
        ) AS mapped, unnest(mapped.names) AS n
    ), '[]'::jsonb),
    fees_level = 'NONE',
    updated_at = NOW(),
    updated_by = 'system';

ALTER TABLE admin_access ENABLE ROW LEVEL SECURITY;
ALTER TABLE admin_access FORCE ROW LEVEL SECURITY;
