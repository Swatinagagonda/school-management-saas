-- ==========================================================================
-- V32 -- "Book a demo" from the public landing page.
--
-- DELIBERATELY NOT TENANT-SCOPED. Every other table in this database
-- carries school_id and a row-level security policy, because every other
-- table belongs to a school. This one is filled in by someone who has no
-- school yet -- that is the entire point of the form -- so there is no
-- tenant to scope it to and nothing to isolate it from.
--
-- The RLS guard in TenantIsolationTest looks for tables that carry
-- school_id and lack a policy. This table has no school_id, so it is exempt
-- by construction rather than by an entry on an exemption list. That is the
-- safer kind of exemption: it cannot rot when somebody adds a column,
-- because adding school_id here would put the table straight back under the
-- guard.
--
-- It holds personal data (a name, a phone, an email), so:
--
--   * consent_at is NOT NULL. A row cannot exist without the moment its
--     subject agreed to be contacted. A boolean "consented" column can be
--     true with nobody able to say when; a timestamp cannot.
--   * Nothing here ever travels in a URL. The form POSTs a body, and the
--     reply is a thank-you with none of it echoed back.
--   * No index on email or phone. Nothing in the product looks a person up
--     by them, and an index is an invitation to start.
-- ==========================================================================

CREATE TABLE demo_requests (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid          UUID         NOT NULL,

    full_name     VARCHAR(120) NOT NULL,
    school_name   VARCHAR(160) NOT NULL,
    city          VARCHAR(80)  NOT NULL,
    phone         VARCHAR(30)  NOT NULL,
    email         VARCHAR(255) NOT NULL,

    -- When they ticked the box, not merely that they did.
    consent_at    TIMESTAMPTZ  NOT NULL,

    -- Where the request came from, for telling the landing page apart from
    -- any later campaign page. Never a referrer or a query string: those
    -- carry whatever the sender put in them.
    source        VARCHAR(40)  NOT NULL DEFAULT 'LANDING',

    -- Follow-up state for whoever works the list.
    status        VARCHAR(20)  NOT NULL DEFAULT 'NEW',
    notes         VARCHAR(500),

    created_at    TIMESTAMPTZ  NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ  NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_demo_requests_uuid UNIQUE (uuid),
    CONSTRAINT ck_demo_requests_status CHECK (status IN ('NEW', 'CONTACTED', 'CONVERTED', 'CLOSED')),
    CONSTRAINT ck_demo_requests_source CHECK (source IN ('LANDING'))
);

-- The only way this table is read: newest first, optionally by state.
CREATE INDEX idx_demo_requests_new ON demo_requests (status, created_at DESC);

COMMENT ON TABLE demo_requests IS
    'Public "book a demo" enquiries. Not tenant-scoped: the sender has no school yet.';
COMMENT ON COLUMN demo_requests.consent_at IS
    'When the sender agreed to be contacted. NOT NULL: no row without consent.';
