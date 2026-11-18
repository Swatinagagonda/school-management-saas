-- ==========================================================================
-- V56 -- One-time Super Admin reset (owner, 2026-11-07).
--
-- SUPER_ADMIN_RESET=<any word> in .env moves the Super Admin to the email and
-- password in BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD at the next
-- start. The app cannot edit .env, so it turns the switch off itself: it
-- keeps a fingerprint (SHA-256) of the word here, and the same word never
-- resets again. A new word is needed for another reset. The word itself and
-- the password are never stored or logged.
-- ==========================================================================

ALTER TABLE platform_settings ADD COLUMN super_admin_reset_hash VARCHAR(64);
