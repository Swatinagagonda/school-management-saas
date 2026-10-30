-- ==========================================================================
-- V38: signing in with a phone number and a one-time code (parents and
-- students only; owner decision 2026-10-30, option B).
--
--   1. users.email becomes optional. A parent who cannot use email gets a
--      login with no email and no password, and signs in by code only.
--
--   2. users.sign_in_phone: the number a portal login signs in with, kept
--      equal to its guardian's or student's phone by the triggers below.
--      Sign-in looks accounts up BEFORE a school is known, so the number
--      must live on users (not under row-level security; see V5), not only
--      on guardians and students (which are). The triggers fire inside the
--      school's own session, so they need no way round the policies.
--
--   3. phone_sign_in_codes: one row per code sent. The code itself is never
--      stored, only its hash. Rows are created even for a number with no
--      login, so the limits behave the same and reveal nothing.
-- ==========================================================================

ALTER TABLE users ALTER COLUMN email DROP NOT NULL;

ALTER TABLE users ADD COLUMN sign_in_phone VARCHAR(30);

-- The last ten digits, so "+91 98450 11111", "098450-11111" and
-- "9845011111" all find the same account (as GuardianKeys compares them).
ALTER TABLE users ADD COLUMN sign_in_phone_key VARCHAR(10)
    GENERATED ALWAYS AS (
        CASE WHEN length(regexp_replace(sign_in_phone, '\D', '', 'g')) >= 10
             THEN right(regexp_replace(sign_in_phone, '\D', '', 'g'), 10)
        END
    ) STORED;

CREATE INDEX idx_users_sign_in_phone_key ON users (sign_in_phone_key) WHERE sign_in_phone_key IS NOT NULL;


-- --------------------------------------------------------------------------
-- Keeping users.sign_in_phone in step with the person behind the login.
--
-- Fires when a guardian or student is given a login, loses one, changes
-- phone, or is deleted. The account a row used to point at forgets the
-- number; the one it points at now takes it.
-- --------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION sync_sign_in_phone() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND OLD.user_id IS NOT NULL AND OLD.user_id IS DISTINCT FROM NEW.user_id THEN
        UPDATE users SET sign_in_phone = NULL WHERE id = OLD.user_id;
    END IF;
    IF NEW.user_id IS NOT NULL THEN
        UPDATE users
           SET sign_in_phone = CASE WHEN NEW.deleted_at IS NULL THEN NEW.phone END
         WHERE id = NEW.user_id;
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_guardians_sign_in_phone
    AFTER INSERT OR UPDATE OF phone, user_id, deleted_at ON guardians
    FOR EACH ROW EXECUTE FUNCTION sync_sign_in_phone();

CREATE TRIGGER trg_students_sign_in_phone
    AFTER INSERT OR UPDATE OF phone, user_id, deleted_at ON students
    FOR EACH ROW EXECUTE FUNCTION sync_sign_in_phone();

-- The logins that exist already. (Run as the migration owner; on a database
-- where that owner is subject to row-level security this finds nothing, and
-- the triggers take over from each row's next change.)
UPDATE users u SET sign_in_phone = g.phone
  FROM guardians g WHERE g.user_id = u.id AND g.deleted_at IS NULL;
UPDATE users u SET sign_in_phone = s.phone
  FROM students s WHERE s.user_id = u.id AND s.deleted_at IS NULL;


-- --------------------------------------------------------------------------
-- phone_sign_in_codes
--
-- phone_key   the last ten digits the code was sent for.
-- code_hash   BCrypt of the six digits; the digits are never stored.
-- attempts    wrong codes tried; at the limit the code is used up.
-- used_at     set when the code is used, superseded or worn out.
-- choice_*    when a number has more than one login: proof that the code
--             was right, for choosing which (its SHA-256 only), and until when.
-- No school_id: a code belongs to a number, not yet to any school.
-- --------------------------------------------------------------------------
CREATE TABLE phone_sign_in_codes (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    phone_key          VARCHAR(10)  NOT NULL,
    code_hash          VARCHAR(100) NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    expires_at         TIMESTAMPTZ  NOT NULL,
    attempts           INT          NOT NULL DEFAULT 0,
    used_at            TIMESTAMPTZ,
    choice_hash        VARCHAR(64),
    choice_expires_at  TIMESTAMPTZ,
    choice_used_at     TIMESTAMPTZ,
    ip_address         VARCHAR(64)
);

CREATE INDEX idx_phone_sign_in_codes_key ON phone_sign_in_codes (phone_key, created_at DESC);
CREATE UNIQUE INDEX uq_phone_sign_in_codes_choice ON phone_sign_in_codes (choice_hash) WHERE choice_hash IS NOT NULL;
