-- ==========================================================================
-- V19 -- Late fees, fine waivers and the school's fee settings.
--
-- Three small changes for STEP 2C:
--
--   1. fee_settings: one row per school holding the late-fee rule and the
--      bank details printed on a fee voucher. A table rather than the
--      schools.settings JSONB because the rule is MONEY: amounts belong in
--      NUMERIC columns with CHECK constraints, not in JSON numbers that a
--      client may parse as floating point.
--
--   2. invoices gain a fine waiver. A waived invoice keeps a zero fine even
--      when the nightly late-fee run comes round again, and records who
--      waived it and why -- the same audit rule concessions follow.
--
--   3. student_concessions gain exempt_late_fee. While such a concession is
--      active, the late-fee rule never applies to that student's invoices.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- fee_settings
--
-- late_fee_mode:
--   NONE     no late fee (the default: a school opts in deliberately)
--   FIXED    late_fee_amount once, as soon as the grace days have passed
--   PER_DAY  late_fee_amount for every day after the grace days
--
-- late_fee_max caps the fine on one invoice; NULL means no cap.
-- --------------------------------------------------------------------------
CREATE TABLE fee_settings (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id            BIGINT        NOT NULL,

    late_fee_mode        VARCHAR(10)   NOT NULL DEFAULT 'NONE',
    late_fee_amount      NUMERIC(12,2) NOT NULL DEFAULT 0,
    late_fee_grace_days  INTEGER       NOT NULL DEFAULT 0,
    late_fee_max         NUMERIC(12,2),

    bank_name            VARCHAR(120),
    bank_account_name    VARCHAR(120),
    bank_account_number  VARCHAR(40),
    bank_ifsc            VARCHAR(20),
    bank_branch          VARCHAR(120),
    upi_id               VARCHAR(80),
    voucher_note         VARCHAR(500),

    created_at           TIMESTAMPTZ   NOT NULL,
    created_by           VARCHAR(100),
    updated_at           TIMESTAMPTZ   NOT NULL,
    updated_by           VARCHAR(100),
    version              BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_fee_settings_school UNIQUE (school_id),
    CONSTRAINT fk_fee_settings_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,

    CONSTRAINT ck_fee_settings_mode CHECK (late_fee_mode IN ('NONE', 'FIXED', 'PER_DAY')),
    CONSTRAINT ck_fee_settings_amount CHECK (late_fee_amount >= 0),
    CONSTRAINT ck_fee_settings_grace CHECK (late_fee_grace_days BETWEEN 0 AND 365),
    CONSTRAINT ck_fee_settings_max CHECK (late_fee_max IS NULL OR late_fee_max > 0)
);

ALTER TABLE fee_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE fee_settings FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON fee_settings
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);


-- --------------------------------------------------------------------------
-- Fine waiver on an invoice.
--
-- The reason is required whenever the waiver is set, for the same reason a
-- concession needs one: an unexplained write-off is how fee fraud happens.
-- --------------------------------------------------------------------------
ALTER TABLE invoices
    ADD COLUMN fine_waived        BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN fine_waive_reason  VARCHAR(255),
    ADD COLUMN fine_waived_by     BIGINT,
    ADD COLUMN fine_waived_at     TIMESTAMPTZ,
    ADD CONSTRAINT fk_invoices_fine_waived_by FOREIGN KEY (fine_waived_by)
        REFERENCES users (id) ON DELETE SET NULL,
    ADD CONSTRAINT ck_invoices_fine_waiver CHECK (
        NOT fine_waived OR (fine_waive_reason IS NOT NULL AND fine_amount = 0)
    );


-- --------------------------------------------------------------------------
-- Late-fee exemption on a concession.
-- --------------------------------------------------------------------------
ALTER TABLE student_concessions
    ADD COLUMN exempt_late_fee BOOLEAN NOT NULL DEFAULT FALSE;
