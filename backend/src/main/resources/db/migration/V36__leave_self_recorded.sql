-- ==========================================================================
-- V36 -- Leave recorded by the only person who could approve it.
--
-- In a school whose head is the only principal or administrator, nobody
-- else can approve their leave (nobody decides on their own). Rather than
-- leave it waiting for ever, it is recorded straight away, and marked so:
-- the history shows it was recorded by the person themselves, not approved
-- by someone else (owner decision, 2026-10-27).
-- ==========================================================================

ALTER TABLE leave_requests ADD COLUMN self_recorded BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE leave_requests ADD CONSTRAINT ck_leave_requests_self_recorded
    CHECK (NOT self_recorded OR (kind = 'STAFF' AND status IN ('APPROVED', 'CANCELLED')));
