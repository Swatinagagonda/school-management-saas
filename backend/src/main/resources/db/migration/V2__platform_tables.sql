-- ==========================================================================
-- V2 -- Platform tables.
--
-- These are the tables that belong to US (the SaaS operator) rather than to
-- any one school:
--
--   plans             the subscription tiers we sell
--   schools           THE TENANT ROOT. Every business row added in later
--                     phases carries a school_id pointing here
--   number_sequences  per-school counters for human-readable document
--                     numbers (invoices, receipts, admission numbers)
--
-- plans and schools are deliberately NOT tenant-scoped and get no row-level
-- security policy in Phase 4: a school is not "inside" a tenant, it *is* the
-- tenant.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- plans
-- --------------------------------------------------------------------------
CREATE TABLE plans (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    code          VARCHAR(30)  NOT NULL,
    name          VARCHAR(60)  NOT NULL,

    -- Price in MINOR units (paisa, cents) as an integer.
    -- Money is never stored as a floating point number: 0.1 has no exact
    -- binary representation, so float arithmetic drifts. Integers cannot.
    price_minor   BIGINT       NOT NULL,
    currency      VARCHAR(3)   NOT NULL DEFAULT 'PKR',

    -- NULL means unlimited. A sentinel like -1 would silently pass a
    -- "count < max" check, so NULL is both honest and safer.
    max_students  INTEGER,
    max_campuses  INTEGER      NOT NULL,

    is_active     BOOLEAN      NOT NULL DEFAULT TRUE,
    display_order INTEGER      NOT NULL DEFAULT 0,

    created_at    TIMESTAMPTZ  NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ  NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_plans_code         UNIQUE (code),
    CONSTRAINT ck_plans_price        CHECK (price_minor >= 0),
    CONSTRAINT ck_plans_max_students CHECK (max_students IS NULL OR max_students > 0),
    CONSTRAINT ck_plans_max_campuses CHECK (max_campuses > 0)
);

COMMENT ON COLUMN plans.price_minor IS 'Price in minor currency units (e.g. paisa). Integer, never floating point.';
COMMENT ON COLUMN plans.max_students IS 'NULL means unlimited.';


-- --------------------------------------------------------------------------
-- schools  (TENANT ROOT)
-- --------------------------------------------------------------------------
CREATE TABLE schools (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- Public identifier. The API exposes this and never the sequential id,
    -- so school records cannot be enumerated from outside.
    uuid           UUID         NOT NULL DEFAULT gen_random_uuid(),

    name           VARCHAR(150) NOT NULL,
    code           VARCHAR(20)  NOT NULL,
    subdomain      VARCHAR(63)  NOT NULL,

    plan_id        BIGINT       NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'TRIAL',
    trial_ends_at  TIMESTAMPTZ,

    email          VARCHAR(255),
    phone          VARCHAR(30),
    address        VARCHAR(500),
    city           VARCHAR(100),
    country        VARCHAR(100),
    logo_url       VARCHAR(500),

    timezone       VARCHAR(50)  NOT NULL DEFAULT 'Asia/Karachi',
    currency       VARCHAR(3)   NOT NULL DEFAULT 'PKR',
    locale         VARCHAR(10)  NOT NULL DEFAULT 'en',

    -- Per-school configuration (grade bands, working days, numbering
    -- prefixes). Created now so the column exists; it is mapped in the
    -- entity in Phase 5, when the settings screens are built.
    settings       JSONB        NOT NULL DEFAULT '{}'::JSONB,

    created_at     TIMESTAMPTZ  NOT NULL,
    created_by     VARCHAR(100),
    updated_at     TIMESTAMPTZ  NOT NULL,
    updated_by     VARCHAR(100),
    version        BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_schools_uuid      UNIQUE (uuid),
    CONSTRAINT uq_schools_code      UNIQUE (code),
    CONSTRAINT uq_schools_subdomain UNIQUE (subdomain),

    -- RESTRICT, not CASCADE: deleting a plan must never silently delete the
    -- schools paying for it.
    CONSTRAINT fk_schools_plan FOREIGN KEY (plan_id)
        REFERENCES plans (id) ON DELETE RESTRICT,

    CONSTRAINT ck_schools_status CHECK (
        status IN ('TRIAL', 'ACTIVE', 'PAST_DUE', 'SUSPENDED', 'CANCELLED')
    ),

    -- Must be a valid DNS label: lowercase letters, digits and hyphens, not
    -- starting or ending with a hyphen. Enforced here as well as in the
    -- service, because the database is the last line of defence.
    CONSTRAINT ck_schools_subdomain_format CHECK (
        subdomain ~ '^[a-z0-9]([a-z0-9-]*[a-z0-9])?$'
    )
);

-- PostgreSQL does NOT index foreign keys automatically. Without this, every
-- "which schools are on this plan" query is a sequential scan.
CREATE INDEX idx_schools_plan   ON schools (plan_id);
CREATE INDEX idx_schools_status ON schools (status);

COMMENT ON TABLE schools IS 'Tenant root. Every business table references this via school_id.';


-- --------------------------------------------------------------------------
-- number_sequences
--
-- Per-school counters for human-readable document numbers such as
-- INV-2026-000451.
--
-- A shared PostgreSQL SEQUENCE cannot be used: it is global, so School A and
-- School B would interleave and each would see gaps in its own numbering.
-- Allocation is an atomic UPDATE ... RETURNING, which takes a row lock and so
-- is safe when two fee counters collect payment simultaneously.
--
-- The entity for this table is added in Phase 6, with the first consumer
-- (student admission numbers). The table is created here because it is
-- platform foundation rather than a feature of any one module.
-- --------------------------------------------------------------------------
CREATE TABLE number_sequences (
    school_id     BIGINT      NOT NULL,
    sequence_key  VARCHAR(40) NOT NULL,
    prefix        VARCHAR(20) NOT NULL DEFAULT '',
    current_value BIGINT      NOT NULL DEFAULT 0,

    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_number_sequences PRIMARY KEY (school_id, sequence_key),
    CONSTRAINT fk_number_sequences_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_number_sequences_value CHECK (current_value >= 0)
);


-- --------------------------------------------------------------------------
-- Seed: subscription plans
--
-- ON CONFLICT DO NOTHING keeps this safe if it is ever replayed against a
-- database that already has the rows.
-- --------------------------------------------------------------------------
INSERT INTO plans (code, name, price_minor, currency, max_students, max_campuses, display_order, created_at, updated_at, created_by, updated_by)
VALUES
    ('FREE',     'Free Forever',   0,        'PKR', 100,  1, 1, NOW(), NOW(), 'system', 'system'),
    ('STARTER',  'Starter',        300000,   'PKR', 300,  1, 2, NOW(), NOW(), 'system', 'system'),
    ('STANDARD', 'Standard',       500000,   'PKR', 800,  2, 3, NOW(), NOW(), 'system', 'system'),
    ('PREMIUM',  'Premium',        1000000,  'PKR', NULL, 5, 4, NOW(), NOW(), 'system', 'system')
ON CONFLICT (code) DO NOTHING;
