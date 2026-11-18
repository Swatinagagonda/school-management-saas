-- ==========================================================================
-- V55 -- Before read-only mode is switched on (owner, 2026-11-07).
--
-- 1. Every existing school on a trial gets a one-time fresh trial of 30 days
--    from today (to the end of that day, India time), so nobody is locked to
--    read-only the moment the rule starts. New schools keep the normal trial
--    from platform settings (14 days). Written to each school's history.
--
-- 2. Schools whose email ends in .example (the sample schools) are test
--    schools too, so "Hide test schools" hides them. The Super Admin can
--    switch the mark per school.
--
-- 3. Demo Valley (the school admin@demo-valley.test signs in to) stays fully
--    usable: Active with no end date, so it never turns read-only.
-- ==========================================================================

-- 1. The fresh trial.
WITH ends AS (
    SELECT ((now() AT TIME ZONE 'Asia/Kolkata')::date + 31)::timestamp AT TIME ZONE 'Asia/Kolkata' - interval '1 second' AS at
)
UPDATE schools SET trial_ends_at = (SELECT at FROM ends)
WHERE status = 'TRIAL';

INSERT INTO subscription_events (school_id, action, detail, done_by, done_at)
SELECT id, 'TRIAL',
       'One-time fresh trial of 30 days before read-only mode, to '
           || to_char((now() AT TIME ZONE 'Asia/Kolkata')::date + 30, 'FMDD Mon YYYY'),
       'System', now()
FROM schools WHERE status = 'TRIAL';

-- 2. Sample schools are test schools.
UPDATE schools s SET is_test = TRUE
WHERE NOT s.is_test
  AND (s.email ILIKE '%.example'
       OR EXISTS (SELECT 1 FROM users u WHERE u.school_id = s.id AND u.email ILIKE '%.example'));

-- 3. Demo Valley never turns read-only.
UPDATE schools s SET status = 'ACTIVE', paid_until = NULL
WHERE EXISTS (SELECT 1 FROM users u WHERE u.school_id = s.id AND lower(u.email) = 'admin@demo-valley.test');

INSERT INTO subscription_events (school_id, action, detail, done_by, done_at)
SELECT s.id, 'PLAN', 'Kept fully usable as the demo school: Active with no end date', 'System', now()
FROM schools s
WHERE EXISTS (SELECT 1 FROM users u WHERE u.school_id = s.id AND lower(u.email) = 'admin@demo-valley.test');
