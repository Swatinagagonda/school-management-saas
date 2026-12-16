-- ==========================================================================
-- V83 -- Staff hiring, step H2 (owner, 2026-12-16): offered pay and hiring letters.
--
-- Offered pay: one amount a month on the candidate, seen and set only with
-- hiring:pay (the server never sends it to anyone else).
--
-- Hiring letters: the offer letter now; the joining letter (H4) and the
-- experience certificate (H5) later, in the same table. Each letter has a
-- serial of its own, per school, year and kind (OFFER-2026-0001), which the
-- database never lets repeat; a counter is never stepped back, so a serial is
-- never used again, even after the 12-month removal. What was printed is kept
-- on the letter, so a reprint is the same letter. No Aadhaar, ever.
--
-- A letter goes with its candidate when a Rejected or Withdrawn candidate is
-- removed after 12 months; a joined candidate's letters are kept. A candidate
-- with letters cannot be deleted by hand.
--
-- No new permission. The school wall (tenant_isolation) on both tables; the
-- campus limit on letters through their candidate or their staff record, as on hiring_rounds (V82).
-- ==========================================================================

ALTER TABLE hiring_candidates ADD COLUMN offered_pay NUMERIC(12,2);
ALTER TABLE hiring_candidates
    ADD CONSTRAINT ck_hiring_candidates_offered_pay CHECK (offered_pay IS NULL OR offered_pay > 0);

CREATE TABLE hiring_letter_counters (
    school_id    BIGINT      NOT NULL,
    year         INTEGER     NOT NULL,
    kind         VARCHAR(12) NOT NULL,
    last_number  INTEGER     NOT NULL,

    CONSTRAINT pk_hiring_letter_counters PRIMARY KEY (school_id, year, kind),
    CONSTRAINT fk_hiring_letter_counters_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_hiring_letter_counters_kind CHECK (kind IN ('OFFER', 'JOINING', 'EXPERIENCE')),
    CONSTRAINT ck_hiring_letter_counters_number CHECK (last_number > 0)
);

ALTER TABLE hiring_letter_counters ENABLE ROW LEVEL SECURITY;
ALTER TABLE hiring_letter_counters FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON hiring_letter_counters
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

CREATE TABLE hiring_letters (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid             UUID          NOT NULL,

    school_id        BIGINT        NOT NULL,
    -- The candidate it was issued to, the staff record (joining letter, experience certificate), or both. Staff who
    -- never came through hiring can still have an experience certificate (H5).
    candidate_id     BIGINT,
    staff_id         BIGINT,

    kind             VARCHAR(12)   NOT NULL,
    serial           VARCHAR(30)   NOT NULL,
    issued_on        DATE          NOT NULL,
    issued_by        VARCHAR(150)  NOT NULL,

    -- As printed.
    person_name      VARCHAR(170)  NOT NULL,
    post             VARCHAR(100)  NOT NULL,
    joining_on       DATE,
    pay              NUMERIC(12,2),
    reporting_to     VARCHAR(150),
    probation        VARCHAR(100),
    working_hours    VARCHAR(100),
    note             VARCHAR(500),

    created_at       TIMESTAMPTZ   NOT NULL,
    created_by       VARCHAR(100),
    updated_at       TIMESTAMPTZ   NOT NULL,
    updated_by       VARCHAR(100),
    version          BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_hiring_letters_uuid UNIQUE (uuid),
    CONSTRAINT uq_hiring_letters_serial UNIQUE (school_id, serial),
    CONSTRAINT fk_hiring_letters_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_hiring_letters_candidate FOREIGN KEY (candidate_id) REFERENCES hiring_candidates (id) ON DELETE CASCADE,
    CONSTRAINT fk_hiring_letters_staff FOREIGN KEY (staff_id) REFERENCES staff (id) ON DELETE RESTRICT,
    CONSTRAINT ck_hiring_letters_whose CHECK (candidate_id IS NOT NULL OR staff_id IS NOT NULL),
    CONSTRAINT ck_hiring_letters_kind CHECK (kind IN ('OFFER', 'JOINING', 'EXPERIENCE')),
    CONSTRAINT ck_hiring_letters_pay CHECK (pay IS NULL OR pay > 0),
    CONSTRAINT ck_hiring_letters_offer CHECK (kind <> 'OFFER' OR joining_on IS NOT NULL)
);

CREATE INDEX idx_hiring_letters_candidate ON hiring_letters (candidate_id, issued_on);
CREATE INDEX idx_hiring_letters_staff ON hiring_letters (staff_id, issued_on);

ALTER TABLE hiring_letters ENABLE ROW LEVEL SECURITY;
ALTER TABLE hiring_letters FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON hiring_letters
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

CREATE POLICY campus_limit ON hiring_letters AS RESTRICTIVE
    USING      (current_campus() IS NULL
                OR EXISTS (SELECT 1 FROM hiring_candidates c WHERE c.id = hiring_letters.candidate_id)
                OR EXISTS (SELECT 1 FROM staff s WHERE s.id = hiring_letters.staff_id))
    WITH CHECK (current_campus() IS NULL
                OR EXISTS (SELECT 1 FROM hiring_candidates c WHERE c.id = hiring_letters.candidate_id)
                OR EXISTS (SELECT 1 FROM staff s WHERE s.id = hiring_letters.staff_id));
