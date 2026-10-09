-- ==========================================================================
-- V29 -- Online fee payment by UPI through Razorpay (STEP 2C-b).
--
-- Each school collects into its own Razorpay account (owner decision). A
-- parent opens a link from a fee reminder or the portal, pays the full
-- balance by UPI, and the payment is recorded as a normal receipt -- but
-- only when the gateway's own signed message (or its API, asked from the
-- server) says the money was taken. Nothing the browser sends is trusted.
--
--   1. payment_gateway_settings: per school, the keys (secrets encrypted by
--      the application with a key it alone holds), on/off, and whether live
--      keys may be used.
--   2. pay_link_index: which school and invoice a pay link belongs to, by
--      the SHA-256 of its token. Deliberately NOT tenant-isolated: the
--      public pay page has no signed-in school, and must find one from the
--      link alone. It holds no names or amounts.
--   3. payment_link_attempts: each gateway link created, for exactly how
--      many paise, so a payment can be checked against what was asked.
--   4. online_payments: every payment the gateway reports, once each:
--      recorded as a receipt, or Refund due with the reason. Never deleted.
--   5. The PAYMENT_RECEIVED parent alert, and payment_gateway:manage.
-- ==========================================================================

CREATE TABLE payment_gateway_settings (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id              BIGINT        NOT NULL,

    enabled                BOOLEAN       NOT NULL DEFAULT FALSE,
    live_allowed           BOOLEAN       NOT NULL DEFAULT FALSE,
    key_id                 VARCHAR(60),
    -- AES-GCM, base64: never the plain secret.
    key_secret_enc         VARCHAR(500),
    webhook_secret_enc     VARCHAR(500),

    created_at             TIMESTAMPTZ   NOT NULL,
    created_by             VARCHAR(100),
    updated_at             TIMESTAMPTZ   NOT NULL,
    updated_by             VARCHAR(100),
    version                BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_payment_gateway_settings_school UNIQUE (school_id),
    CONSTRAINT fk_payment_gateway_settings_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE
);

ALTER TABLE payment_gateway_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_gateway_settings FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON payment_gateway_settings
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);


CREATE TABLE pay_link_index (
    token_hash   CHAR(64)     PRIMARY KEY,
    school_id    BIGINT       NOT NULL,
    invoice_id   BIGINT       NOT NULL UNIQUE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT fk_pay_link_index_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_pay_link_index_invoice FOREIGN KEY (invoice_id)
        REFERENCES invoices (id) ON DELETE CASCADE
);


CREATE TABLE payment_link_attempts (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid              UUID          NOT NULL UNIQUE,
    school_id         BIGINT        NOT NULL,
    invoice_id        BIGINT        NOT NULL,

    gateway           VARCHAR(20)   NOT NULL,
    gateway_link_id   VARCHAR(60)   NOT NULL,
    short_url         VARCHAR(300)  NOT NULL,
    -- Whole paise, as the gateway was asked: 1234.56 rupees is 123456.
    amount_paise      BIGINT        NOT NULL,
    status            VARCHAR(12)   NOT NULL,
    expires_at        TIMESTAMPTZ   NOT NULL,

    created_at        TIMESTAMPTZ   NOT NULL,
    created_by        VARCHAR(100),
    updated_at        TIMESTAMPTZ   NOT NULL,
    updated_by        VARCHAR(100),
    version           BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_payment_link_attempts_link UNIQUE (school_id, gateway_link_id),
    CONSTRAINT fk_payment_link_attempts_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_payment_link_attempts_invoice FOREIGN KEY (invoice_id)
        REFERENCES invoices (id),
    CONSTRAINT ck_payment_link_attempts_status CHECK (status IN ('OPEN', 'PAID', 'EXPIRED', 'CANCELLED')),
    CONSTRAINT ck_payment_link_attempts_amount CHECK (amount_paise > 0)
);

CREATE INDEX idx_payment_link_attempts_school ON payment_link_attempts (school_id);
CREATE INDEX idx_payment_link_attempts_invoice ON payment_link_attempts (school_id, invoice_id, status);

ALTER TABLE payment_link_attempts ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_link_attempts FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON payment_link_attempts
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);


CREATE TABLE online_payments (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                UUID          NOT NULL UNIQUE,
    school_id           BIGINT        NOT NULL,

    gateway             VARCHAR(20)   NOT NULL,
    gateway_payment_id  VARCHAR(60)   NOT NULL,
    gateway_link_id     VARCHAR(60),
    -- How the payment was confirmed: the signed webhook, or the gateway's API.
    confirmed_by        VARCHAR(20)   NOT NULL,
    invoice_id          BIGINT,
    student_id          BIGINT,
    amount_paise        BIGINT        NOT NULL,
    currency            VARCHAR(3)    NOT NULL,
    method              VARCHAR(20),
    paid_at             TIMESTAMPTZ   NOT NULL,

    status              VARCHAR(12)   NOT NULL,
    reason              VARCHAR(500),
    payment_id          BIGINT,
    refund_note         VARCHAR(500),
    refunded_at         TIMESTAMPTZ,
    refunded_by         BIGINT,

    created_at          TIMESTAMPTZ   NOT NULL,
    created_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ   NOT NULL,
    updated_by          VARCHAR(100),
    version             BIGINT        NOT NULL DEFAULT 0,

    -- Once each: a webhook sent twice records nothing twice.
    CONSTRAINT uq_online_payments_gateway_payment UNIQUE (school_id, gateway, gateway_payment_id),
    CONSTRAINT fk_online_payments_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_online_payments_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id),
    CONSTRAINT fk_online_payments_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_online_payments_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
    CONSTRAINT fk_online_payments_refunded_by FOREIGN KEY (refunded_by) REFERENCES users (id),
    CONSTRAINT ck_online_payments_status CHECK (status IN ('RECORDED', 'REFUND_DUE', 'REFUNDED')),
    CONSTRAINT ck_online_payments_confirmed CHECK (confirmed_by IN ('WEBHOOK', 'GATEWAY_API')),
    -- A recorded payment has its receipt; one due a refund has its reason.
    CONSTRAINT ck_online_payments_recorded CHECK (status <> 'RECORDED' OR payment_id IS NOT NULL),
    CONSTRAINT ck_online_payments_reason CHECK (status = 'RECORDED' OR reason IS NOT NULL)
);

CREATE INDEX idx_online_payments_school ON online_payments (school_id, created_at DESC);
CREATE INDEX idx_online_payments_invoice ON online_payments (school_id, invoice_id);

ALTER TABLE online_payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE online_payments FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON online_payments
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

-- Money that reached the school is never forgotten: no deletes.
REVOKE DELETE ON online_payments FROM school_app;


-- --------------------------------------------------------------------------
-- "Payment received" to the parent, by the fee reminders' channel.
-- --------------------------------------------------------------------------
ALTER TABLE message_outbox DROP CONSTRAINT ck_message_outbox_alert;
ALTER TABLE message_outbox ADD CONSTRAINT ck_message_outbox_alert CHECK (
    alert IN ('ABSENCE', 'FEE_DUE_SOON', 'FEE_OVERDUE', 'RESULTS_PUBLISHED', 'PAYMENT_RECEIVED'));

ALTER TABLE messaging_settings ADD COLUMN payment_receipts_enabled BOOLEAN NOT NULL DEFAULT TRUE;


-- --------------------------------------------------------------------------
-- payment_gateway:manage, for SCHOOL_ADMIN only.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('payment_gateway:manage', 'payment_gateway', 'manage',
     'Online payment keys and settings, online payments, and marking a refund done')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN' AND p.code = 'payment_gateway:manage'
ON CONFLICT DO NOTHING;
