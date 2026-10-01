-- ==========================================================================
-- V21 -- Staff salary: monthly slips worked out from staff attendance.
--
--   1. payroll_settings: how a day's pay is worked out, and whether late
--      arrivals cost pay. One row per school; none means the defaults.
--
--   2. salary_slips: one per staff member per month. The attendance counts
--      and the arithmetic are stored on the slip, so a slip printed next year
--      shows what was paid even after the register or the basic salary has
--      changed.
--
--   3. salary_slip_lines: bonuses and deductions added by hand.
--
--   4. Two permissions: payroll:read and payroll:manage.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- payroll_settings
--
-- day_basis: what one day's pay is.
--   CALENDAR_DAYS  basic / days in the month (30 or 31). Weekly offs and
--                  holidays are paid days. The usual way in Indian schools.
--   WORKING_DAYS   basic / the school's working days that month.
--
-- lates_per_day_cut: every this many late arrivals in a month cost one day's
-- pay. 0 switches it off, which is the default.
-- --------------------------------------------------------------------------
CREATE TABLE payroll_settings (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id          BIGINT       NOT NULL,

    day_basis          VARCHAR(15)  NOT NULL DEFAULT 'CALENDAR_DAYS',
    lates_per_day_cut  INTEGER      NOT NULL DEFAULT 0,

    created_at         TIMESTAMPTZ  NOT NULL,
    created_by         VARCHAR(100),
    updated_at         TIMESTAMPTZ  NOT NULL,
    updated_by         VARCHAR(100),
    version            BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_payroll_settings_school UNIQUE (school_id),
    CONSTRAINT fk_payroll_settings_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,

    CONSTRAINT ck_payroll_day_basis CHECK (day_basis IN ('CALENDAR_DAYS', 'WORKING_DAYS')),
    CONSTRAINT ck_payroll_lates CHECK (lates_per_day_cut BETWEEN 0 AND 31)
);


-- --------------------------------------------------------------------------
-- salary_slips
--
-- pay_period is the month, "2026-10", the same shape as an invoice's
-- billing period.
--
-- status: DRAFT (figures still change when the month is generated again),
-- ISSUED (locked), PAID, CANCELLED (kept, with a reason; never deleted once
-- issued). A draft can be deleted: nothing has been promised yet.
--
-- Day counts are working days only, except not_employed_days, which follows
-- the day basis. cut_days is how many days' pay the attendance costs:
-- absent + half of each half day + the late rule + days before joining.
-- --------------------------------------------------------------------------
CREATE TABLE salary_slips (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                UUID          NOT NULL,
    school_id           BIGINT        NOT NULL,
    staff_id            BIGINT        NOT NULL,
    slip_number         VARCHAR(30)   NOT NULL,
    pay_period          VARCHAR(7)    NOT NULL,
    status              VARCHAR(10)   NOT NULL DEFAULT 'DRAFT',

    -- The rule the figures were worked out with.
    day_basis           VARCHAR(15)   NOT NULL,
    lates_per_day_cut   INTEGER       NOT NULL,
    basis_days          INTEGER       NOT NULL,

    present_days        INTEGER       NOT NULL DEFAULT 0,
    late_days           INTEGER       NOT NULL DEFAULT 0,
    half_days           INTEGER       NOT NULL DEFAULT 0,
    absent_days         INTEGER       NOT NULL DEFAULT 0,
    leave_days          INTEGER       NOT NULL DEFAULT 0,
    off_days            INTEGER       NOT NULL DEFAULT 0,
    unmarked_days       INTEGER       NOT NULL DEFAULT 0,
    not_employed_days   INTEGER       NOT NULL DEFAULT 0,
    cut_days            NUMERIC(5,1)  NOT NULL DEFAULT 0,

    basic_salary        NUMERIC(12,2) NOT NULL,
    attendance_cut      NUMERIC(12,2) NOT NULL DEFAULT 0,
    bonus_total         NUMERIC(12,2) NOT NULL DEFAULT 0,
    deduction_total     NUMERIC(12,2) NOT NULL DEFAULT 0,
    net_pay             NUMERIC(12,2) NOT NULL,

    generated_at        TIMESTAMPTZ   NOT NULL,
    issued_at           TIMESTAMPTZ,
    issued_by           BIGINT,
    paid_on             DATE,
    payment_method      VARCHAR(20),
    payment_reference   VARCHAR(80),
    paid_by             BIGINT,
    -- The expense recorded when it was paid. An expense can be deleted by
    -- hand; the slip stays paid.
    expense_id          BIGINT,
    cancelled_at        TIMESTAMPTZ,
    cancelled_by        BIGINT,
    cancel_reason       VARCHAR(255),

    created_at          TIMESTAMPTZ   NOT NULL,
    created_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ   NOT NULL,
    updated_by          VARCHAR(100),
    version             BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_salary_slips_uuid UNIQUE (uuid),
    CONSTRAINT uq_salary_slips_number UNIQUE (school_id, slip_number),

    CONSTRAINT fk_salary_slips_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_salary_slips_staff FOREIGN KEY (staff_id)
        REFERENCES staff (id) ON DELETE RESTRICT,
    CONSTRAINT fk_salary_slips_issuer FOREIGN KEY (issued_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_salary_slips_payer FOREIGN KEY (paid_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_salary_slips_canceller FOREIGN KEY (cancelled_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_salary_slips_expense FOREIGN KEY (expense_id)
        REFERENCES expenses (id) ON DELETE SET NULL,

    CONSTRAINT ck_salary_slips_period CHECK (pay_period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT ck_salary_slips_status CHECK (status IN ('DRAFT', 'ISSUED', 'PAID', 'CANCELLED')),
    CONSTRAINT ck_salary_slips_basis CHECK (day_basis IN ('CALENDAR_DAYS', 'WORKING_DAYS')),
    CONSTRAINT ck_salary_slips_days CHECK (
        basis_days >= 0 AND present_days >= 0 AND late_days >= 0 AND half_days >= 0
        AND absent_days >= 0 AND leave_days >= 0 AND off_days >= 0
        AND unmarked_days >= 0 AND not_employed_days >= 0 AND cut_days >= 0
    ),
    CONSTRAINT ck_salary_slips_money CHECK (
        basic_salary >= 0 AND attendance_cut >= 0 AND attendance_cut <= basic_salary
        AND bonus_total >= 0 AND deduction_total >= 0
        AND net_pay = basic_salary - attendance_cut + bonus_total - deduction_total
    ),
    -- A draft may show deductions larger than the pay, so the clerk can see
    -- and fix it; nothing past a draft can.
    CONSTRAINT ck_salary_slips_net CHECK (status = 'DRAFT' OR net_pay >= 0),
    CONSTRAINT ck_salary_slips_paid CHECK (
        status <> 'PAID' OR (paid_on IS NOT NULL AND payment_method IS NOT NULL)
    ),
    CONSTRAINT ck_salary_slips_cancelled CHECK (
        status <> 'CANCELLED' OR (cancel_reason IS NOT NULL AND cancel_reason <> '')
    )
);

-- One live slip per person per month. A cancelled one does not count, so a
-- month can be paid again after a mistake.
CREATE UNIQUE INDEX uq_salary_slips_live ON salary_slips (school_id, staff_id, pay_period)
    WHERE status <> 'CANCELLED';
CREATE INDEX idx_salary_slips_period ON salary_slips (school_id, pay_period);
CREATE INDEX idx_salary_slips_staff ON salary_slips (staff_id, pay_period DESC);


-- --------------------------------------------------------------------------
-- salary_slip_lines: a bonus or a deduction, with the clerk's own label.
-- --------------------------------------------------------------------------
CREATE TABLE salary_slip_lines (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid         UUID          NOT NULL,
    school_id    BIGINT        NOT NULL,
    slip_id      BIGINT        NOT NULL,
    kind         VARCHAR(10)   NOT NULL,
    label        VARCHAR(80)   NOT NULL,
    amount       NUMERIC(12,2) NOT NULL,

    created_at   TIMESTAMPTZ   NOT NULL,
    created_by   VARCHAR(100),
    updated_at   TIMESTAMPTZ   NOT NULL,
    updated_by   VARCHAR(100),
    version      BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_salary_slip_lines_uuid UNIQUE (uuid),
    CONSTRAINT fk_salary_slip_lines_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_salary_slip_lines_slip FOREIGN KEY (slip_id)
        REFERENCES salary_slips (id) ON DELETE CASCADE,

    CONSTRAINT ck_salary_slip_lines_kind CHECK (kind IN ('BONUS', 'DEDUCTION')),
    CONSTRAINT ck_salary_slip_lines_amount CHECK (amount > 0),
    CONSTRAINT ck_salary_slip_lines_label CHECK (label <> '')
);

CREATE INDEX idx_salary_slip_lines_slip ON salary_slip_lines (slip_id);


-- --------------------------------------------------------------------------
-- Row-level security: the same four steps every tenant table gets.
-- --------------------------------------------------------------------------
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY['payroll_settings', 'salary_slips', 'salary_slip_lines']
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
-- Permissions, for SCHOOL_ADMIN and ACCOUNTANT. Granted here because later
-- permissions are not inherited from V3's one-off grant (see V14). Teachers
-- and other staff get neither: nobody else's pay is theirs to see.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('payroll:read',   'payroll', 'read',   'View salary slips'),
    ('payroll:manage', 'payroll', 'manage', 'Generate, issue and pay salary slips')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code IN ('SCHOOL_ADMIN', 'ACCOUNTANT')
  AND p.code IN ('payroll:read', 'payroll:manage')
ON CONFLICT DO NOTHING;
