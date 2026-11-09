-- ==========================================================================
-- V58 -- Demo schools (owner, 2026-11-09).
--
-- A demo school is the public "Try the demo" school: built by the system,
-- rebuilt every night, read-only for visitors. It is marked once, when it is
-- made, and the mark never changes -- so a real school can never become a
-- demo school (and be cleaned away), and a demo school never becomes real.
--
-- Its ID comes from its own series, DEMO-001, DEMO-002, ..., so it never
-- uses up an SCH number. Every school has exactly one of the two numbers.
--
-- Nothing existing is marked: Demo Valley and every real school stay as
-- they are.
-- ==========================================================================

CREATE SEQUENCE demo_number_seq AS BIGINT START WITH 1 NO CYCLE;

ALTER TABLE schools ADD COLUMN is_demo BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE schools ADD COLUMN demo_number BIGINT;
ALTER TABLE schools ADD CONSTRAINT uq_schools_demo_number UNIQUE (demo_number);
ALTER SEQUENCE demo_number_seq OWNED BY schools.demo_number;

-- The SCH number is now given by the trigger below, so a demo school does
-- not take one.
ALTER TABLE schools ALTER COLUMN school_number DROP DEFAULT;
ALTER TABLE schools ALTER COLUMN school_number DROP NOT NULL;

ALTER TABLE schools ADD CONSTRAINT ck_schools_one_number CHECK (
    (is_demo AND school_number IS NULL AND demo_number IS NOT NULL)
    OR (NOT is_demo AND school_number IS NOT NULL AND demo_number IS NULL));

-- A demo school is never a test school and never pays.
ALTER TABLE schools ADD CONSTRAINT ck_schools_demo_not_test CHECK (NOT (is_demo AND is_test));

CREATE FUNCTION schools_give_number() RETURNS trigger AS $$
BEGIN
    IF NEW.is_demo THEN
        NEW.school_number := NULL;
        NEW.demo_number := nextval('demo_number_seq');
    ELSE
        NEW.demo_number := NULL;
        IF NEW.school_number IS NULL THEN
            NEW.school_number := nextval('school_number_seq');
        END IF;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_schools_give_number BEFORE INSERT ON schools
    FOR EACH ROW EXECUTE FUNCTION schools_give_number();

-- Neither number, nor the demo mark, ever changes.
CREATE OR REPLACE FUNCTION schools_keep_number() RETURNS trigger AS $$
BEGIN
    IF NEW.school_number IS DISTINCT FROM OLD.school_number
        OR NEW.demo_number IS DISTINCT FROM OLD.demo_number THEN
        RAISE EXCEPTION 'A school ID never changes';
    END IF;
    IF NEW.is_demo IS DISTINCT FROM OLD.is_demo THEN
        RAISE EXCEPTION 'A school is a demo school from the start or never';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- A demo school never has payments.
CREATE FUNCTION subscription_payments_no_demo() RETURNS trigger AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM schools WHERE id = NEW.school_id AND is_demo) THEN
        RAISE EXCEPTION 'A demo school has no payments';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_subscription_payments_no_demo BEFORE INSERT OR UPDATE ON subscription_payments
    FOR EACH ROW EXECUTE FUNCTION subscription_payments_no_demo();
