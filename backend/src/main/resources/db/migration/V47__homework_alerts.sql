-- ============================================================================
-- V47: Homework reaches families (owner, 2026-11-06), Homework step two.
--
--   1. One evening message per child, at the school's chosen time (6 pm by
--      default), listing the homework due on the next school day. The day it
--      was last sent for is kept, so it is never sent twice for one day.
--   2. "Send now" for urgent homework: sent at once, and left out of that
--      evening's message (homework.sent_now_at).
--   3. The HOMEWORK parent alert (phone) and notification type (inbox).
-- ============================================================================

ALTER TABLE homework ADD COLUMN sent_now_at TIMESTAMPTZ;

ALTER TABLE messaging_settings ADD COLUMN homework_enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE messaging_settings ADD COLUMN homework_route VARCHAR(20) NOT NULL DEFAULT 'WHATSAPP_THEN_SMS';
ALTER TABLE messaging_settings ADD COLUMN homework_send_at TIME NOT NULL DEFAULT '18:00';
ALTER TABLE messaging_settings ADD COLUMN homework_sent_for DATE;
ALTER TABLE messaging_settings ADD CONSTRAINT ck_messaging_settings_homework_route
    CHECK (homework_route IN ('WHATSAPP_THEN_SMS', 'SMS', 'WHATSAPP'));

ALTER TABLE message_outbox DROP CONSTRAINT ck_message_outbox_alert;
ALTER TABLE message_outbox ADD CONSTRAINT ck_message_outbox_alert CHECK (
    alert IN ('ABSENCE', 'FEE_DUE_SOON', 'FEE_OVERDUE', 'RESULTS_PUBLISHED', 'PAYMENT_RECEIVED', 'HOMEWORK'));

ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type CHECK (
    type IN ('NOTICE', 'ATTENDANCE_ABSENCE', 'INVOICE_GENERATED',
             'RESULT_PUBLISHED', 'RESULT_CORRECTED', 'LEAVE', 'HOMEWORK', 'ANNOUNCEMENT', 'SYSTEM')
);
