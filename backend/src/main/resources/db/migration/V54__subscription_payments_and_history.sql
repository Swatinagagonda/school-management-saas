-- ==========================================================================
-- V54 -- Super Admin: payments, history and test schools (owner, 2026-11-07).
--
-- subscription_payments: each payment the Super Admin records by hand (UPI
-- or bank). source is MANUAL today; a payment gateway later records its own
-- with source GATEWAY in the same table, so the Payments page needs no change.
--
-- subscription_events: every change the Super Admin makes to a school --
-- trial given, payment and activation, plan changed, suspended, reactivated,
-- notes changed -- with who and when. Kept for good.
--
-- schools.is_test: the many test schools the automated tests made, hidden
-- from the Super Admin's list by default. Marked here from their .test email
-- addresses, and changeable per school.
--
-- None of these tables is a school's own data, so no row-level security:
-- only Super Admin endpoints read or write them.
-- ==========================================================================

CREATE TABLE subscription_payments (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,
    school_id       BIGINT        NOT NULL,
    plan_id         BIGINT        NOT NULL,
    period_months   INTEGER       NOT NULL,
    amount_minor    BIGINT        NOT NULL,
    currency        VARCHAR(3)    NOT NULL DEFAULT 'INR',
    method          VARCHAR(10)   NOT NULL,
    reference       VARCHAR(100)  NOT NULL,
    paid_on         DATE          NOT NULL,
    paid_until      DATE          NOT NULL,
    source          VARCHAR(10)   NOT NULL DEFAULT 'MANUAL',
    recorded_by     VARCHAR(150),

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_subscription_payments_uuid UNIQUE (uuid),
    CONSTRAINT fk_subscription_payments_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE RESTRICT,
    CONSTRAINT fk_subscription_payments_plan FOREIGN KEY (plan_id) REFERENCES plans (id) ON DELETE RESTRICT,
    CONSTRAINT ck_subscription_payments_period CHECK (period_months BETWEEN 1 AND 60),
    CONSTRAINT ck_subscription_payments_amount CHECK (amount_minor >= 0),
    CONSTRAINT ck_subscription_payments_method CHECK (method IN ('UPI', 'BANK')),
    CONSTRAINT ck_subscription_payments_source CHECK (source IN ('MANUAL', 'GATEWAY'))
);

CREATE INDEX idx_subscription_payments_school ON subscription_payments (school_id, paid_on DESC);
CREATE INDEX idx_subscription_payments_paid_on ON subscription_payments (paid_on DESC);

CREATE TABLE subscription_events (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id       BIGINT        NOT NULL,
    action          VARCHAR(30)   NOT NULL,
    detail          VARCHAR(500)  NOT NULL,
    done_by         VARCHAR(150),
    done_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT fk_subscription_events_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE RESTRICT
);

CREATE INDEX idx_subscription_events_school ON subscription_events (school_id, done_at DESC);

ALTER TABLE schools ADD COLUMN is_test BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE schools s SET is_test = TRUE
WHERE s.email ILIKE '%.test'
   OR EXISTS (SELECT 1 FROM users u WHERE u.school_id = s.id AND u.email ILIKE '%.test');
