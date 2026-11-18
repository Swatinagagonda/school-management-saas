-- ==========================================================================
-- V60 -- The platform's own tables, locked away from every school
-- (owner, 2026-11-13).
--
-- demo_builds, subscription_events and subscription_payments carry a
-- school_id, but they are the Super Admin's records: rebuild history, plan
-- changes and payments. Only platform work reads or writes them, and platform
-- work runs with no school in context (app.current_school unset). A school
-- account always runs with its school in context.
--
-- So, unlike the school tables (rows of the current school only), these
-- policies show rows only when NO school is in context. A school account,
-- even reading its own school's rows, sees nothing and can add nothing.
-- ENABLE and FORCE, so the table's owner is held to it too.
-- ==========================================================================

DO $$
DECLARE
    platform_table TEXT;
BEGIN
    FOREACH platform_table IN ARRAY ARRAY['demo_builds', 'subscription_events', 'subscription_payments']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', platform_table);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', platform_table);
        EXECUTE format($policy$
            CREATE POLICY platform_only ON %I
                USING      (NULLIF(current_setting('app.current_school', true), '') IS NULL)
                WITH CHECK (NULLIF(current_setting('app.current_school', true), '') IS NULL)
        $policy$, platform_table);
    END LOOP;
END
$$;
