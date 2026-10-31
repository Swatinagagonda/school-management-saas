-- ==========================================================================
-- V42: the QR code on staff ID cards (owner, 2026-10-31). Staff cards only:
-- student cards carry no code.
--
--   1. staff: the office can switch a card off (lost, damaged, misused) and
--      on again. A switched-off card fails the verify page and cannot check
--      in. Reissuing makes a new code and switches the card on.
--   2. staff_checkin_settings.new_cards_only: once a school has handed out
--      the new cards, the admin can stop the old printed check-in cards
--      working. Off until the admin turns it on.
--   3. staff_card:verify: open the verify page. Every staff role; never the
--      portal roles (parents and students).
-- ==========================================================================

ALTER TABLE staff
    ADD COLUMN card_switched_off_at     TIMESTAMPTZ,
    ADD COLUMN card_switched_off_reason VARCHAR(200),
    ADD COLUMN card_switched_off_by     BIGINT REFERENCES users (id);

ALTER TABLE staff_checkin_settings
    ADD COLUMN new_cards_only BOOLEAN NOT NULL DEFAULT FALSE;

INSERT INTO permissions (code, resource, action, description) VALUES
    ('staff_card:verify', 'staff_card', 'verify', 'Check a staff ID card by scanning its QR code')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL
  AND r.code IN ('SCHOOL_ADMIN', 'PRINCIPAL', 'OFFICE_CLERK', 'TEACHER', 'ACCOUNTANT', 'STAFF')
  AND p.code = 'staff_card:verify'
ON CONFLICT DO NOTHING;
