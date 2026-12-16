-- ==========================================================================
-- V82 -- Staff hiring, step H1 (owner, 2026-12-15): candidates and interview rounds.
--
-- A candidate moves through Applied, Shortlisted, Interview, Selected, Offer
-- sent and Joined, or ends Rejected or Withdrawn. Joined is set only by the
-- joining step (H3), never by hand. Each candidate has a simple list of
-- interview rounds: the round, who interviewed, the day, the result and notes.
-- No Aadhaar is stored anywhere (owner rule). Offered pay comes in H2.
--
-- Two new permissions, approved by the owner: hiring:manage (candidates,
-- rounds, letters and joining) and hiring:pay (see and set offered pay). The
-- Principal role holds both. The School Admin role holds both too, but each
-- sits under its own switch ("Hiring", "Hiring: offered pay") that is off for
-- every admin until the principal turns it on (Admin access). No other role
-- gets them.
--
-- Rejected and Withdrawn candidates are deleted, with their rounds, 12 months
-- after that stage by a nightly job; Joined candidates never are.
--
-- New tables only; nothing existing changes. The school wall
-- (tenant_isolation) on both; the campus limit on candidates by campus, as on
-- admission_enquiries (V71), and on rounds through their candidate.
-- ==========================================================================

INSERT INTO permissions (code, resource, action, description) VALUES
    ('hiring:manage', 'hiring', 'manage', 'Candidates, interview rounds, hiring letters and joining'),
    ('hiring:pay', 'hiring', 'pay', 'See and set the pay offered to a candidate')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code IN ('PRINCIPAL', 'SCHOOL_ADMIN')
  AND p.code IN ('hiring:manage', 'hiring:pay')
ON CONFLICT DO NOTHING;

CREATE TABLE hiring_candidates (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid          UUID          NOT NULL,

    school_id     BIGINT        NOT NULL,
    campus_id     BIGINT,

    first_name    VARCHAR(80)   NOT NULL,
    last_name     VARCHAR(80)   NOT NULL,
    phone         VARCHAR(30)   NOT NULL,
    email         VARCHAR(255),
    applied_for   VARCHAR(100)  NOT NULL,
    staff_type    VARCHAR(20)   NOT NULL,
    applied_on    DATE          NOT NULL,

    stage         VARCHAR(15)   NOT NULL DEFAULT 'APPLIED',
    -- The day it reached its stage: the 12 months for Rejected and Withdrawn count from here.
    stage_on      DATE          NOT NULL,
    notes         VARCHAR(2000),

    created_at    TIMESTAMPTZ   NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ   NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_hiring_candidates_uuid UNIQUE (uuid),
    CONSTRAINT fk_hiring_candidates_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_hiring_candidates_campus FOREIGN KEY (campus_id) REFERENCES campuses (id) ON DELETE SET NULL,
    CONSTRAINT ck_hiring_candidates_stage CHECK (
        stage IN ('APPLIED', 'SHORTLISTED', 'INTERVIEW', 'SELECTED', 'OFFER_SENT', 'JOINED', 'REJECTED', 'WITHDRAWN')
    ),
    CONSTRAINT ck_hiring_candidates_staff_type CHECK (staff_type IN ('TEACHING', 'NON_TEACHING', 'ADMIN')),
    CONSTRAINT ck_hiring_candidates_names CHECK (btrim(first_name) <> '' AND btrim(last_name) <> ''),
    CONSTRAINT ck_hiring_candidates_applied_for CHECK (btrim(applied_for) <> ''),
    CONSTRAINT ck_hiring_candidates_dates CHECK (stage_on >= applied_on)
);

CREATE INDEX idx_hiring_candidates_stage ON hiring_candidates (school_id, stage, stage_on);
CREATE INDEX idx_hiring_candidates_campus ON hiring_candidates (campus_id);

ALTER TABLE hiring_candidates ENABLE ROW LEVEL SECURITY;
ALTER TABLE hiring_candidates FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON hiring_candidates
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

CREATE POLICY campus_limit ON hiring_candidates AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());

CREATE TRIGGER trg_hiring_candidates_campus_default BEFORE INSERT ON hiring_candidates
    FOR EACH ROW EXECUTE FUNCTION campus_default();

CREATE TABLE hiring_rounds (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid          UUID          NOT NULL,

    school_id     BIGINT        NOT NULL,
    candidate_id  BIGINT        NOT NULL,

    round_name    VARCHAR(100)  NOT NULL,
    interviewer   VARCHAR(150)  NOT NULL,
    held_on       DATE          NOT NULL,
    result        VARCHAR(10)   NOT NULL,
    notes         VARCHAR(1000),

    created_at    TIMESTAMPTZ   NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ   NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_hiring_rounds_uuid UNIQUE (uuid),
    CONSTRAINT fk_hiring_rounds_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_hiring_rounds_candidate FOREIGN KEY (candidate_id) REFERENCES hiring_candidates (id) ON DELETE CASCADE,
    CONSTRAINT ck_hiring_rounds_result CHECK (result IN ('PASSED', 'FAILED', 'ON_HOLD')),
    CONSTRAINT ck_hiring_rounds_text CHECK (btrim(round_name) <> '' AND btrim(interviewer) <> '')
);

CREATE INDEX idx_hiring_rounds_candidate ON hiring_rounds (candidate_id, held_on);

ALTER TABLE hiring_rounds ENABLE ROW LEVEL SECURITY;
ALTER TABLE hiring_rounds FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON hiring_rounds
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

CREATE POLICY campus_limit ON hiring_rounds AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM hiring_candidates c WHERE c.id = hiring_rounds.candidate_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM hiring_candidates c WHERE c.id = hiring_rounds.candidate_id));
