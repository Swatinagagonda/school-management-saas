-- ==========================================================================
-- V52 -- School ID and subscription dates (owner, 2026-11-07).
--
-- school_number: a running number, never reused, never changed. Shown as
-- SCH + at least three digits (SCH001 ... SCH999, SCH1000). Existing schools
-- are numbered in the order they registered.
--
-- paid_until: the last day a paying school is covered (manual payments now,
-- automatic billing later). platform_notes: the Super Admin's notes box.
--
-- platform_settings: one row, the Super Admin's own numbers -- the trial a
-- new school gets, the grace after a plan ends before read-only, and how
-- early "Your plan ends in N days" shows.
-- ==========================================================================

CREATE SEQUENCE school_number_seq AS BIGINT START WITH 1 NO CYCLE;

ALTER TABLE schools ADD COLUMN school_number BIGINT;

UPDATE schools s SET school_number = n.rn
FROM (SELECT id, ROW_NUMBER() OVER (ORDER BY created_at, id) AS rn FROM schools) n
WHERE s.id = n.id;

SELECT setval('school_number_seq', COALESCE((SELECT MAX(school_number) FROM schools), 0) + 1, false);

ALTER TABLE schools ALTER COLUMN school_number SET DEFAULT nextval('school_number_seq');
ALTER TABLE schools ALTER COLUMN school_number SET NOT NULL;
ALTER TABLE schools ADD CONSTRAINT uq_schools_school_number UNIQUE (school_number);
ALTER SEQUENCE school_number_seq OWNED BY schools.school_number;

-- Never changed once given.
CREATE FUNCTION schools_keep_number() RETURNS trigger AS $$
BEGIN
    IF NEW.school_number IS DISTINCT FROM OLD.school_number THEN
        RAISE EXCEPTION 'A school ID never changes';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_schools_keep_number BEFORE UPDATE ON schools
    FOR EACH ROW EXECUTE FUNCTION schools_keep_number();

ALTER TABLE schools ADD COLUMN paid_until DATE;
ALTER TABLE schools ADD COLUMN platform_notes TEXT;

CREATE TABLE platform_settings (
    id                  SMALLINT     PRIMARY KEY DEFAULT 1,
    default_trial_days  INTEGER      NOT NULL DEFAULT 14,
    grace_days          INTEGER      NOT NULL DEFAULT 7,
    warning_days        INTEGER      NOT NULL DEFAULT 14,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_by          VARCHAR(100),

    CONSTRAINT ck_platform_settings_one CHECK (id = 1),
    CONSTRAINT ck_platform_settings_days CHECK (
        default_trial_days BETWEEN 0 AND 365 AND grace_days BETWEEN 0 AND 90 AND warning_days BETWEEN 0 AND 90)
);

INSERT INTO platform_settings (id) VALUES (1);
