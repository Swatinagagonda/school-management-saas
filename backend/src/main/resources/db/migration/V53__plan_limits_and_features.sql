-- ==========================================================================
-- V53 -- Plan limits and feature switches (owner, 2026-11-07), edited by the
-- Super Admin, never in code.
--
-- max_staff: active staff a school may have; NULL means no limit.
-- features:  the switched-on features, as a JSON list of codes:
--            AI, ONLINE_PAYMENTS, PARENT_PORTAL.
--
-- Every school today is on Free, so every plan starts with every feature on:
-- nothing a school uses today stops working because of this migration. The
-- Super Admin switches features off per plan when ready.
--
-- Prices were seeded in PKR by V2; this product sells in India, so INR. The
-- amounts are the Super Admin's to change.
-- ==========================================================================

ALTER TABLE plans ADD COLUMN max_staff INTEGER;
ALTER TABLE plans ADD COLUMN features JSONB NOT NULL DEFAULT '["AI", "ONLINE_PAYMENTS", "PARENT_PORTAL"]'::jsonb;
ALTER TABLE plans ADD CONSTRAINT ck_plans_max_staff CHECK (max_staff IS NULL OR max_staff >= 0);
ALTER TABLE plans ADD CONSTRAINT ck_plans_features_list CHECK (jsonb_typeof(features) = 'array');

UPDATE plans SET max_staff = 25  WHERE code = 'FREE';
UPDATE plans SET max_staff = 50  WHERE code = 'STARTER';
UPDATE plans SET max_staff = 120 WHERE code = 'STANDARD';
UPDATE plans SET max_staff = NULL WHERE code = 'PREMIUM';

UPDATE plans SET currency = 'INR' WHERE currency = 'PKR';
