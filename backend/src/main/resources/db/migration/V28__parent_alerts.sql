-- ==========================================================================
-- V28 -- Parent alerts by SMS and WhatsApp (STEP 2G-a).
--
-- The in-app inbox reaches only parents with a portal login. Most parents
-- have none, so absence, fee and result alerts also go to the primary
-- guardian's phone. Nothing is sent from the request that caused it: every
-- message is first a row here, and a background sender works through them.
--
--   1. message_outbox: one row per message -- who, which number, which
--      channel, the exact text, and what became of it. A unique key per
--      alert means the same alert is never queued twice.
--
--   2. messaging_settings: per school, which alerts are on, the channel,
--      the fee reminder days, quiet hours and a daily cap. One row per
--      school; none means the defaults (owner decisions, 2026-10-06).
--
--   3. guardians: an opt-out from alerts, and the day the parent agreed to
--      WhatsApp (WhatsApp needs the parent's agreement; without it, SMS).
--
--   4. messaging:manage, for SCHOOL_ADMIN: the settings, the message log
--      and sending a failed message again.
-- ==========================================================================

CREATE TABLE message_outbox (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                UUID          NOT NULL UNIQUE,
    school_id           BIGINT        NOT NULL,

    -- What and for whom.
    alert               VARCHAR(30)   NOT NULL,
    student_id          BIGINT,
    guardian_id         BIGINT,
    recipient_name      VARCHAR(170),
    -- The number as sent (+91...), or as on file when it could not be used.
    phone               VARCHAR(30),
    channel             VARCHAR(12)   NOT NULL,
    body                VARCHAR(1000) NOT NULL,
    -- One alert, one row: "absence:<student>:<date>", "fee-before:<invoice>".
    dedupe_key          VARCHAR(120)  NOT NULL,

    -- What became of it.
    status              VARCHAR(12)   NOT NULL,
    detail              VARCHAR(500),
    provider            VARCHAR(30),
    provider_message_id VARCHAR(120),
    attempts            INT           NOT NULL DEFAULT 0,
    -- Not before this instant: quiet hours, and the gap between retries.
    send_after          TIMESTAMPTZ   NOT NULL,
    handed_over_at      TIMESTAMPTZ,

    created_at          TIMESTAMPTZ   NOT NULL,
    created_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ   NOT NULL,
    updated_by          VARCHAR(100),
    version             BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_message_outbox_dedupe UNIQUE (school_id, dedupe_key),
    CONSTRAINT fk_message_outbox_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_message_outbox_student FOREIGN KEY (student_id)
        REFERENCES students (id) ON DELETE SET NULL,
    CONSTRAINT fk_message_outbox_guardian FOREIGN KEY (guardian_id)
        REFERENCES guardians (id) ON DELETE SET NULL,

    CONSTRAINT ck_message_outbox_alert CHECK (
        alert IN ('ABSENCE', 'FEE_DUE_SOON', 'FEE_OVERDUE', 'RESULTS_PUBLISHED')),
    CONSTRAINT ck_message_outbox_channel CHECK (channel IN ('SMS', 'WHATSAPP')),
    CONSTRAINT ck_message_outbox_status CHECK (
        status IN ('QUEUED', 'SENDING', 'SENT', 'TEST', 'FAILED', 'SKIPPED')),
    CONSTRAINT ck_message_outbox_attempts CHECK (attempts >= 0)
);

CREATE INDEX idx_message_outbox_school ON message_outbox (school_id);
-- The sender's question: what is queued and due?
CREATE INDEX idx_message_outbox_due ON message_outbox (school_id, status, send_after);
-- The log, newest first; and the daily cap's count.
CREATE INDEX idx_message_outbox_created ON message_outbox (school_id, created_at DESC);
CREATE INDEX idx_message_outbox_handed ON message_outbox (school_id, handed_over_at);

ALTER TABLE message_outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE message_outbox FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON message_outbox
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);


CREATE TABLE messaging_settings (
    id                        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id                 BIGINT       NOT NULL,

    absence_enabled           BOOLEAN      NOT NULL DEFAULT TRUE,
    absence_route             VARCHAR(20)  NOT NULL DEFAULT 'WHATSAPP_THEN_SMS',
    fee_reminders_enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
    fee_route                 VARCHAR(20)  NOT NULL DEFAULT 'WHATSAPP_THEN_SMS',
    results_enabled           BOOLEAN      NOT NULL DEFAULT TRUE,
    results_route             VARCHAR(20)  NOT NULL DEFAULT 'WHATSAPP_THEN_SMS',

    -- Fee reminders: this many days before the due date; then the day after
    -- it, and every repeat_days after that, at most overdue_max times.
    reminder_days_before      INT          NOT NULL DEFAULT 3,
    overdue_repeat_days       INT          NOT NULL DEFAULT 7,
    overdue_max               INT          NOT NULL DEFAULT 3,
    -- Overdue reminders to a student exempt from late fees: off unless the
    -- school switches them on (owner decision).
    remind_late_fee_exempt    BOOLEAN      NOT NULL DEFAULT FALSE,

    -- Nothing goes out between these times on the school's clock; it waits.
    quiet_from                TIME         NOT NULL DEFAULT '21:00',
    quiet_until               TIME         NOT NULL DEFAULT '08:00',

    -- At most this many messages handed over a day; the rest are not sent
    -- and an administrator is told, once that day.
    daily_cap                 INT          NOT NULL DEFAULT 500,
    cap_warned_on             DATE,

    created_at                TIMESTAMPTZ  NOT NULL,
    created_by                VARCHAR(100),
    updated_at                TIMESTAMPTZ  NOT NULL,
    updated_by                VARCHAR(100),
    version                   BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_messaging_settings_school UNIQUE (school_id),
    CONSTRAINT fk_messaging_settings_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_messaging_settings_routes CHECK (
        absence_route IN ('WHATSAPP_THEN_SMS', 'SMS', 'WHATSAPP')
        AND fee_route IN ('WHATSAPP_THEN_SMS', 'SMS', 'WHATSAPP')
        AND results_route IN ('WHATSAPP_THEN_SMS', 'SMS', 'WHATSAPP')),
    CONSTRAINT ck_messaging_settings_days CHECK (
        reminder_days_before BETWEEN 0 AND 30
        AND overdue_repeat_days BETWEEN 1 AND 60
        AND overdue_max BETWEEN 0 AND 10),
    CONSTRAINT ck_messaging_settings_cap CHECK (daily_cap BETWEEN 0 AND 100000)
);

ALTER TABLE messaging_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE messaging_settings FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON messaging_settings
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);


-- --------------------------------------------------------------------------
-- The parent's choices.
-- --------------------------------------------------------------------------
ALTER TABLE guardians ADD COLUMN alerts_opt_out     BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE guardians ADD COLUMN whatsapp_agreed_on DATE;


-- --------------------------------------------------------------------------
-- messaging:manage, for SCHOOL_ADMIN only.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('messaging:manage', 'messaging', 'manage', 'Parent alert settings, the message log, and sending a message again')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN' AND p.code = 'messaging:manage'
ON CONFLICT DO NOTHING;
