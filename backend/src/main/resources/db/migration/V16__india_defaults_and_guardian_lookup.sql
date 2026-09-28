-- ==========================================================================
-- V16 -- Defaults for schools in India, and fast parent lookup.
--
-- Two unrelated changes that STEP 1 needs, kept small on purpose.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- New schools default to India.
--
-- Only the DEFAULTS change. Existing schools keep the currency they have:
-- every amount they have stored was recorded in that currency, so switching
-- it silently would change what those numbers mean. A school can still change
-- its own settings on the School profile page.
-- --------------------------------------------------------------------------
ALTER TABLE schools ALTER COLUMN currency SET DEFAULT 'INR';
ALTER TABLE schools ALTER COLUMN timezone SET DEFAULT 'Asia/Kolkata';
ALTER TABLE schools ALTER COLUMN locale   SET DEFAULT 'en-IN';


-- --------------------------------------------------------------------------
-- Guardian lookup keys, so siblings share one parent record.
--
-- The same phone number arrives as "+91 98765 43210", "09876543210" or
-- "98765-43210". Comparing the typed text would miss every one of those, and
-- the admission clerk would create a duplicate parent. The key is the last ten
-- digits -- an Indian mobile number without its country or trunk prefix.
--
-- The national ID is compared without spaces, dashes or letter case, for the
-- same reason.
--
-- Expression indexes rather than new columns: the lookup query uses exactly
-- these expressions, so PostgreSQL can answer it from the index, and the
-- guardians table itself does not change.
-- --------------------------------------------------------------------------
CREATE INDEX idx_guardians_phone_key
    ON guardians (school_id, (right(regexp_replace(phone, '[^0-9]', '', 'g'), 10)))
    WHERE deleted_at IS NULL;

CREATE INDEX idx_guardians_national_id_key
    ON guardians (school_id, (upper(regexp_replace(national_id, '[^A-Za-z0-9]', '', 'g'))))
    WHERE deleted_at IS NULL AND national_id IS NOT NULL;
