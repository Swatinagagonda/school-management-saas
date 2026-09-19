-- ==========================================================================
-- V5 -- Database-level tenant isolation.
--
-- This is isolation LAYER 4. The other three (a signed JWT claim, a
-- request-scoped TenantContext, and Hibernate's @TenantId filter) all live in
-- application code, so all three fail together if the application has a bug.
-- This layer is enforced by PostgreSQL itself: a query with no WHERE clause,
-- a hand-written native query, or a forgotten filter still cannot cross
-- tenants.
--
-- CRITICAL: row-level security is bypassed entirely by superusers and by any
-- role with BYPASSRLS. The application therefore connects as the non-superuser
-- role created below. If it ever connects as postgres again, every policy here
-- silently stops protecting anything.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- Privileges for the application role.
--
-- Flyway keeps running as the superuser because migrations need DDL rights.
-- The application itself gets DML only: it can read and write rows, and
-- cannot alter the schema.
-- --------------------------------------------------------------------------
DO $$
DECLARE
    app_role TEXT := 'school_app';
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = app_role) THEN
        RAISE EXCEPTION
            'Role % does not exist. Create it before migrating; see docs/DEVELOPMENT_GUIDE.md',
            app_role;
    END IF;

    EXECUTE format('GRANT USAGE ON SCHEMA public TO %I', app_role);
    EXECUTE format(
        'GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO %I', app_role);
    EXECUTE format('GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO %I', app_role);

    -- Tables created by later migrations must be reachable too, without
    -- having to remember a GRANT in every migration.
    EXECUTE format(
        'ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO %I',
        app_role);
    EXECUTE format(
        'ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO %I',
        app_role);

    -- Deliberately NOT granted: the application cannot rewrite its own audit
    -- history. (The table arrives in a later phase; this is a reminder of the
    -- intent.)
END $$;


-- --------------------------------------------------------------------------
-- Row-level security on every tenant-scoped table.
--
-- USING      filters SELECT, UPDATE and DELETE.
-- WITH CHECK filters INSERT and UPDATE, so a tenant cannot WRITE a row
--            belonging to another tenant either.
--
-- current_setting(..., true) returns NULL rather than raising when the
-- setting is absent, and "school_id = NULL" is never true. The failure mode
-- is therefore "no rows", not "all rows" -- it fails closed.
--
-- FORCE ROW LEVEL SECURITY matters: without it the table OWNER is exempt from
-- its own policies.
-- --------------------------------------------------------------------------
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY['campuses', 'academic_sessions']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', tenant_table);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', tenant_table);

        EXECUTE format($policy$
            CREATE POLICY tenant_isolation ON %I
                USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
                WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
        $policy$, tenant_table);
    END LOOP;
END $$;


-- --------------------------------------------------------------------------
-- Why some tables are deliberately NOT under RLS.
--
--   plans     Global reference data, shared by every school. Nothing to isolate.
--
--   schools   A school is not inside a tenant; it IS the tenant. Access is
--             controlled by the application, and a user only ever resolves
--             their own school from a signed token claim.
--
--   users,    Authentication must find an account BEFORE a tenant is known:
--   roles,    login is given an email and nothing else. A policy keyed on
--   permissions,  app.current_school would make login impossible, and a policy
--   user_roles,   with an escape hatch for the auth path would be a hole
--   role_permissions,  wide enough to drive through. These tables are scoped
--   refresh_tokens     explicitly in the service layer instead, and every such
--                      query is covered by the isolation test suite.
--
-- This is a real, deliberate trade-off rather than an oversight, and it is the
-- weakest point in the tenancy design. It is revisited in Phase 16, when
-- login can be scoped by subdomain and a tenant becomes known before the
-- credential check.
--
-- Everything created from Phase 6 onwards (students, staff, attendance, fees,
-- exams) IS tenant-scoped and MUST get the treatment above. A test asserts
-- that every table carrying a school_id column has a policy, so forgetting is
-- a build failure rather than a breach.
-- --------------------------------------------------------------------------
