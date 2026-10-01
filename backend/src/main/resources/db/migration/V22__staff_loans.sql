-- ==========================================================================
-- V22 -- Staff loans, repaid from salary.
--
--   1. staff_loans: an interest-free advance to a staff member. Requested,
--      then approved (and handed over) or rejected; closed when repaid.
--
--   2. salary_slip_lines.loan_id: a deduction that repays a loan. Generating
--      a month adds one to each draft slip, and the line is the repayment.
--
--   3. staff_loan_repayments: money paid back by hand, to settle early.
--
--   4. staff_loan_skips: a month in which a loan is not deducted, so
--      generating the month again does not bring the deduction back.
--
--   5. One permission: loan:approve, for SCHOOL_ADMIN only.
--
-- What has been repaid is never stored as a running total. It is counted
-- from issued and paid slips and from repayments, so a cancelled slip gives
-- its instalment back without anything to keep in step.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- staff_loans
--
-- instalment: what each month's salary repays. A month whose pay is too
-- small repays less, and the loan runs a little longer.
-- start_period: the first month to deduct, "2026-10".
-- decision_note: why it was rejected, or why the request was withdrawn.
-- --------------------------------------------------------------------------
CREATE TABLE staff_loans (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                    UUID          NOT NULL,
    school_id               BIGINT        NOT NULL,
    staff_id                BIGINT        NOT NULL,
    loan_number             VARCHAR(30)   NOT NULL,
    status                  VARCHAR(10)   NOT NULL DEFAULT 'REQUESTED',

    amount                  NUMERIC(12,2) NOT NULL,
    instalment              NUMERIC(12,2) NOT NULL,
    start_period            VARCHAR(7)    NOT NULL,
    reason                  VARCHAR(255)  NOT NULL,

    requested_by            BIGINT,
    approved_by             BIGINT,
    approved_at             TIMESTAMPTZ,
    disbursed_on            DATE,
    disbursement_method     VARCHAR(20),
    disbursement_reference  VARCHAR(80),
    -- The expense recorded when the money was handed over.
    expense_id              BIGINT,
    decided_by              BIGINT,
    decision_note           VARCHAR(255),
    closed_at               TIMESTAMPTZ,

    created_at              TIMESTAMPTZ   NOT NULL,
    created_by              VARCHAR(100),
    updated_at              TIMESTAMPTZ   NOT NULL,
    updated_by              VARCHAR(100),
    version                 BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_staff_loans_uuid UNIQUE (uuid),
    CONSTRAINT uq_staff_loans_number UNIQUE (school_id, loan_number),

    CONSTRAINT fk_staff_loans_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_loans_staff FOREIGN KEY (staff_id)
        REFERENCES staff (id) ON DELETE RESTRICT,
    CONSTRAINT fk_staff_loans_requester FOREIGN KEY (requested_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_staff_loans_approver FOREIGN KEY (approved_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_staff_loans_decider FOREIGN KEY (decided_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_staff_loans_expense FOREIGN KEY (expense_id)
        REFERENCES expenses (id) ON DELETE SET NULL,

    CONSTRAINT ck_staff_loans_status CHECK (
        status IN ('REQUESTED', 'APPROVED', 'CLOSED', 'REJECTED', 'CANCELLED')
    ),
    CONSTRAINT ck_staff_loans_amounts CHECK (amount > 0 AND instalment > 0 AND instalment <= amount),
    CONSTRAINT ck_staff_loans_period CHECK (start_period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT ck_staff_loans_reason CHECK (reason <> ''),
    -- An approved loan was handed over: when and how is on record.
    CONSTRAINT ck_staff_loans_disbursed CHECK (
        status NOT IN ('APPROVED', 'CLOSED')
        OR (approved_at IS NOT NULL AND disbursed_on IS NOT NULL AND disbursement_method IS NOT NULL)
    ),
    CONSTRAINT ck_staff_loans_decision CHECK (
        status NOT IN ('REJECTED', 'CANCELLED') OR (decision_note IS NOT NULL AND decision_note <> '')
    )
);

CREATE INDEX idx_staff_loans_staff ON staff_loans (staff_id, status);
CREATE INDEX idx_staff_loans_status ON staff_loans (school_id, status);


-- --------------------------------------------------------------------------
-- A salary deduction that repays a loan. RESTRICT: a loan with repayments
-- on slips is history and is never deleted.
-- --------------------------------------------------------------------------
ALTER TABLE salary_slip_lines ADD COLUMN loan_id BIGINT;
ALTER TABLE salary_slip_lines ADD CONSTRAINT fk_salary_slip_lines_loan
    FOREIGN KEY (loan_id) REFERENCES staff_loans (id) ON DELETE RESTRICT;
ALTER TABLE salary_slip_lines ADD CONSTRAINT ck_salary_slip_lines_loan
    CHECK (loan_id IS NULL OR kind = 'DEDUCTION');
CREATE INDEX idx_salary_slip_lines_loan ON salary_slip_lines (loan_id) WHERE loan_id IS NOT NULL;


-- --------------------------------------------------------------------------
-- staff_loan_repayments: paid back by hand.
-- --------------------------------------------------------------------------
CREATE TABLE staff_loan_repayments (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,
    school_id       BIGINT        NOT NULL,
    loan_id         BIGINT        NOT NULL,
    amount          NUMERIC(12,2) NOT NULL,
    paid_on         DATE          NOT NULL,
    payment_method  VARCHAR(20)   NOT NULL,
    reference       VARCHAR(80),
    recorded_by     BIGINT,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_staff_loan_repayments_uuid UNIQUE (uuid),
    CONSTRAINT fk_staff_loan_repayments_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_loan_repayments_loan FOREIGN KEY (loan_id)
        REFERENCES staff_loans (id) ON DELETE RESTRICT,
    CONSTRAINT fk_staff_loan_repayments_recorder FOREIGN KEY (recorded_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_staff_loan_repayments_amount CHECK (amount > 0)
);

CREATE INDEX idx_staff_loan_repayments_loan ON staff_loan_repayments (loan_id);


-- --------------------------------------------------------------------------
-- staff_loan_skips: "not this month", for hardship.
-- --------------------------------------------------------------------------
CREATE TABLE staff_loan_skips (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id    BIGINT       NOT NULL,
    loan_id      BIGINT       NOT NULL,
    pay_period   VARCHAR(7)   NOT NULL,

    created_at   TIMESTAMPTZ  NOT NULL,
    created_by   VARCHAR(100),
    updated_at   TIMESTAMPTZ  NOT NULL,
    updated_by   VARCHAR(100),
    version      BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_staff_loan_skips UNIQUE (loan_id, pay_period),
    CONSTRAINT fk_staff_loan_skips_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_loan_skips_loan FOREIGN KEY (loan_id)
        REFERENCES staff_loans (id) ON DELETE CASCADE,
    CONSTRAINT ck_staff_loan_skips_period CHECK (pay_period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$')
);


-- --------------------------------------------------------------------------
-- Row-level security: the same four steps every tenant table gets.
-- --------------------------------------------------------------------------
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY['staff_loans', 'staff_loan_repayments', 'staff_loan_skips']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', tenant_table);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', tenant_table);

        EXECUTE format($policy$
            CREATE POLICY tenant_isolation ON %I
                USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
                WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
        $policy$, tenant_table);
    END LOOP;
END $$;


-- --------------------------------------------------------------------------
-- loan:approve, for SCHOOL_ADMIN only (owner decision, 2026-10-01): an
-- accountant records requests and repayments but cannot approve a loan.
-- Recording and repaying use payroll:manage.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('loan:approve', 'loan', 'approve', 'Approve or reject staff loans')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN' AND p.code = 'loan:approve'
ON CONFLICT DO NOTHING;
