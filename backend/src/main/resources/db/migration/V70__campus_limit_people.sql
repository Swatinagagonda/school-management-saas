-- ==========================================================================
-- V70 -- The campus limit, step 2 of the branch admin plan: people
-- (owner, 2026-12-01).
--
-- One central rule in the database, beside the school wall (V5): when the
-- request belongs to an admin of one campus, the app publishes that campus
-- as app.current_campus (TenantAwareTransactionManager), and these rules see
-- it. For everyone else nothing is published and nothing changes.
--
--   * RESTRICTIVE: it narrows the school wall, never widens it. A branch
--     admin sees only their campus's students and staff; records with no
--     campus are hidden from them (the owner's choice). Every list, detail,
--     report, export and print that reads these tables is covered, including
--     ones that read the database directly.
--   * WITH CHECK: a branch admin cannot move a record to another campus, or
--     save one into it.
--   * A student or staff member a branch admin adds with no campus is put in
--     their campus by a trigger, so a new record never vanishes from them.
-- ==========================================================================

-- The campus this request is limited to; NULL for every campus.
CREATE FUNCTION current_campus() RETURNS BIGINT
    LANGUAGE sql STABLE
AS $$ SELECT NULLIF(current_setting('app.current_campus', true), '')::BIGINT $$;

CREATE POLICY campus_limit ON students AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());

CREATE POLICY campus_limit ON staff AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());

CREATE FUNCTION campus_default() RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.campus_id IS NULL AND current_campus() IS NOT NULL THEN
        NEW.campus_id := current_campus();
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER trg_students_campus_default BEFORE INSERT ON students
    FOR EACH ROW EXECUTE FUNCTION campus_default();

CREATE TRIGGER trg_staff_campus_default BEFORE INSERT ON staff
    FOR EACH ROW EXECUTE FUNCTION campus_default();
