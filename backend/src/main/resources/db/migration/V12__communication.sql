-- ==========================================================================
-- V12 -- Notices and notifications.
--
-- Three tables, and the split between the last two is the whole point.
--
--   notices                what the school wrote, once, for an audience
--   notifications          one person's copy of something worth knowing
--   notification_deliveries  one attempt to get that copy to them, per channel
--
-- Separating delivery from the notification is what lets a later phase add
-- email, SMS and WhatsApp without touching anything that CREATES a
-- notification. A producer says "this happened, tell this audience"; it does
-- not know or care how many pipes that turns into.
--
-- The alternative -- a `sent_email BOOLEAN` on notifications -- looks simpler
-- for exactly as long as there is one channel, and then needs a migration and
-- a rewrite of every producer for the second.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- notices  (NOT-1, NOT-2)
--
-- A notice is editorial content with an audience and a validity window. It is
-- NOT a notification: publishing one FANS OUT into notifications, and the
-- notice survives as the thing that was published.
-- --------------------------------------------------------------------------
CREATE TABLE notices (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid              UUID         NOT NULL,

    school_id         BIGINT       NOT NULL,

    title             VARCHAR(200) NOT NULL,
    content           TEXT         NOT NULL,

    audience          VARCHAR(20)  NOT NULL DEFAULT 'ALL',
    -- Set only when audience is CLASS or SECTION. A CHECK below makes the
    -- two agree, so a SECTION notice cannot exist without a section.
    target_class_id   BIGINT,
    target_section_id BIGINT,

    -- NOT-2. publish_from defaults to "now" at publication; publish_until
    -- NULL means "until archived". A notice outside its window is still
    -- PUBLISHED -- it has simply stopped being current, which is a different
    -- fact from having been withdrawn.
    publish_from      TIMESTAMPTZ,
    publish_until     TIMESTAMPTZ,

    status            VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    is_pinned         BOOLEAN      NOT NULL DEFAULT FALSE,

    published_at      TIMESTAMPTZ,
    published_by      BIGINT,

    created_at        TIMESTAMPTZ  NOT NULL,
    created_by        VARCHAR(100),
    updated_at        TIMESTAMPTZ  NOT NULL,
    updated_by        VARCHAR(100),
    version           BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_notices_uuid UNIQUE (uuid),

    CONSTRAINT fk_notices_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_notices_class FOREIGN KEY (target_class_id)
        REFERENCES school_classes (id) ON DELETE CASCADE,
    CONSTRAINT fk_notices_section FOREIGN KEY (target_section_id)
        REFERENCES sections (id) ON DELETE CASCADE,
    CONSTRAINT fk_notices_published_by FOREIGN KEY (published_by)
        REFERENCES users (id) ON DELETE SET NULL,

    CONSTRAINT ck_notices_audience CHECK (
        audience IN ('ALL', 'STAFF', 'TEACHERS', 'PARENTS', 'STUDENTS', 'CLASS', 'SECTION')
    ),
    CONSTRAINT ck_notices_status CHECK (
        status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')
    ),

    -- A targeted notice must carry its target, and an untargeted one must not.
    -- Without this, "audience = SECTION, target_section_id = NULL" is storable
    -- and every reader has to guess what it meant.
    CONSTRAINT ck_notices_target CHECK (
        (audience = 'CLASS'   AND target_class_id IS NOT NULL AND target_section_id IS NULL)
     OR (audience = 'SECTION' AND target_section_id IS NOT NULL AND target_class_id IS NULL)
     OR (audience NOT IN ('CLASS', 'SECTION')
         AND target_class_id IS NULL AND target_section_id IS NULL)
    ),

    -- Same reasoning as ck_exams_published in V11: a published row must carry
    -- when, and by implication that it really went through the publish path.
    CONSTRAINT ck_notices_published CHECK (
        status <> 'PUBLISHED' OR (published_at IS NOT NULL AND publish_from IS NOT NULL)
    ),
    CONSTRAINT ck_notices_window CHECK (
        publish_until IS NULL OR publish_from IS NULL OR publish_until > publish_from
    )
);

CREATE INDEX idx_notices_school ON notices (school_id);
-- The board query: "what is live for me, newest first".
CREATE INDEX idx_notices_board ON notices (school_id, status, publish_from DESC);


-- --------------------------------------------------------------------------
-- notifications  (NOT-3, NOT-4)
--
-- One row per person per thing. A notice published to forty teachers makes
-- forty rows, because read state is per person -- there is no such thing as
-- "the staff room has read this".
--
-- Deliberately DENORMALISED: title and body are copied in rather than joined
-- from the source. A notification is a record of what someone was told at the
-- time. If the notice is later edited, the inbox must not silently rewrite
-- history.
-- --------------------------------------------------------------------------
CREATE TABLE notifications (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid         UUID         NOT NULL,

    school_id    BIGINT       NOT NULL,
    user_id      BIGINT       NOT NULL,

    type         VARCHAR(30)  NOT NULL,
    title        VARCHAR(200) NOT NULL,
    body         TEXT         NOT NULL,

    -- Where clicking it should go, e.g. '/notices/<uuid>'. A relative path,
    -- never a full URL: an absolute URL in a notification is an open-redirect
    -- waiting to be clicked.
    link         VARCHAR(300),

    -- What it is about, for deduplication and for cleanup when the subject is
    -- deleted. Intentionally a loose pair rather than a real FK -- a
    -- notification outlives the thing it refers to.
    entity_type  VARCHAR(40),
    entity_id    BIGINT,

    read_at      TIMESTAMPTZ,

    created_at   TIMESTAMPTZ  NOT NULL,
    created_by   VARCHAR(100),
    updated_at   TIMESTAMPTZ  NOT NULL,
    updated_by   VARCHAR(100),
    version      BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_notifications_uuid UNIQUE (uuid),

    CONSTRAINT fk_notifications_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,

    CONSTRAINT ck_notifications_type CHECK (
        type IN ('NOTICE', 'ATTENDANCE_ABSENCE', 'INVOICE_GENERATED',
                 'RESULT_PUBLISHED', 'ANNOUNCEMENT', 'SYSTEM')
    ),
    CONSTRAINT ck_notifications_link CHECK (link IS NULL OR link LIKE '/%')
);

CREATE INDEX idx_notifications_school ON notifications (school_id);
-- NOT-3: the unread badge is `WHERE user_id = ? AND read_at IS NULL`, run on
-- every page load of every session. A partial index keeps it proportional to
-- what is unread rather than to everything the user has ever been sent.
CREATE INDEX idx_notifications_unread ON notifications (school_id, user_id)
    WHERE read_at IS NULL;
CREATE INDEX idx_notifications_inbox ON notifications (school_id, user_id, created_at DESC);


-- --------------------------------------------------------------------------
-- notification_deliveries  (NOT-5)
--
-- One attempt to put one notification through one channel.
--
-- IN_APP is satisfied the moment the notifications row exists, so its
-- delivery is recorded SENT immediately. EMAIL, SMS and WHATSAPP have no
-- provider account yet, so their adapter records SKIPPED and says why. It
-- does NOT record SENT: a delivery table that claims messages were sent when
-- nothing left the building is worse than no delivery table at all.
-- --------------------------------------------------------------------------
CREATE TABLE notification_deliveries (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                UUID         NOT NULL,

    school_id           BIGINT       NOT NULL,
    notification_id     BIGINT       NOT NULL,

    channel             VARCHAR(20)  NOT NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'PENDING',

    provider_message_id VARCHAR(120),
    error               VARCHAR(500),
    sent_at             TIMESTAMPTZ,

    created_at          TIMESTAMPTZ  NOT NULL,
    created_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ  NOT NULL,
    updated_by          VARCHAR(100),
    version             BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_notification_deliveries_uuid UNIQUE (uuid),
    -- One attempt per channel per notification. Re-running a fan-out must not
    -- be able to double-send once a real provider is wired in.
    CONSTRAINT uq_notification_deliveries UNIQUE (school_id, notification_id, channel),

    CONSTRAINT fk_notification_deliveries_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_notification_deliveries_notification FOREIGN KEY (notification_id)
        REFERENCES notifications (id) ON DELETE CASCADE,

    CONSTRAINT ck_notification_deliveries_channel CHECK (
        channel IN ('IN_APP', 'EMAIL', 'SMS', 'WHATSAPP')
    ),
    CONSTRAINT ck_notification_deliveries_status CHECK (
        status IN ('PENDING', 'SENT', 'FAILED', 'SKIPPED')
    ),
    -- SENT means it actually went. Enforcing the timestamp here is what stops
    -- a future adapter from marking success without evidence.
    CONSTRAINT ck_notification_deliveries_sent CHECK (
        status <> 'SENT' OR sent_at IS NOT NULL
    ),
    CONSTRAINT ck_notification_deliveries_error CHECK (
        status <> 'FAILED' OR error IS NOT NULL
    )
);

CREATE INDEX idx_notification_deliveries_school ON notification_deliveries (school_id);
CREATE INDEX idx_notification_deliveries_notification
    ON notification_deliveries (notification_id);
-- For the future retry job: "what is still pending or failed on this channel?"
CREATE INDEX idx_notification_deliveries_pending
    ON notification_deliveries (school_id, channel, status)
    WHERE status IN ('PENDING', 'FAILED');


-- ==========================================================================
-- Row-level security: the same four steps every tenant table gets.
-- ==========================================================================
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY[
        'notices', 'notifications', 'notification_deliveries'
    ]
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
