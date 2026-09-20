-- ==========================================================================
-- V10 -- Fees.
--
-- The module where correctness matters most. A bug here is not a defect,
-- it is a lost customer: a parent double-billed, or a receipt that does not
-- reconcile, destroys trust in a way a broken report never does.
--
-- Three principles run through this migration.
--
-- 1. MONEY IS NUMERIC(12,2), NEVER A FLOAT. Binary floating point cannot
--    represent 0.1 exactly. In a ledger that produces balances off by a
--    paisa which then diverge with every operation.
--
-- 2. DERIVED TOTALS ARE CHECKED, NOT TRUSTED. net = gross - discount + fine
--    and balance = net - paid are CHECK constraints, so code that computes
--    them wrongly fails loudly at the INSERT instead of quietly storing a
--    wrong balance a parent later argues with.
--
-- 3. NOTHING FINANCIAL IS EVER DELETED. Invoices are voided, payments are
--    reversed by a compensating row (FEE-12). A deleted payment is an
--    unanswerable question six months later.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- fee_heads  (FEE-1)
--
-- The catalogue: "Tuition", "Transport", "Admission". What a given class
-- actually pays is set by a structure; this is only the definition.
-- --------------------------------------------------------------------------
CREATE TABLE fee_heads (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,

    school_id       BIGINT        NOT NULL,

    name            VARCHAR(100)  NOT NULL,
    code            VARCHAR(20)   NOT NULL,
    head_type       VARCHAR(20)   NOT NULL DEFAULT 'RECURRING',

    -- A starting point when building a structure, not a price. The structure
    -- item carries the amount that is actually billed.
    default_amount  NUMERIC(12,2),

    -- Security deposits come back; tuition does not. Refundability belongs to
    -- the head because it is a property of the charge, not of one invoice.
    is_refundable   BOOLEAN       NOT NULL DEFAULT FALSE,
    display_order   INTEGER       NOT NULL DEFAULT 0,

    deleted_at      TIMESTAMPTZ,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_fee_heads_uuid UNIQUE (uuid),
    CONSTRAINT fk_fee_heads_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,

    CONSTRAINT ck_fee_heads_type CHECK (
        head_type IN ('RECURRING', 'ONE_TIME', 'OPTIONAL')
    ),
    CONSTRAINT ck_fee_heads_amount CHECK (default_amount IS NULL OR default_amount >= 0)
);

CREATE INDEX idx_fee_heads_school ON fee_heads (school_id);
CREATE UNIQUE INDEX uq_fee_heads_code
    ON fee_heads (school_id, code) WHERE deleted_at IS NULL;


-- --------------------------------------------------------------------------
-- fee_structures  (FEE-2)
--
-- What one class pays in one session. Scoped to a campus optionally, because
-- the same grade can cost different amounts at different campuses.
-- --------------------------------------------------------------------------
CREATE TABLE fee_structures (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid        UUID         NOT NULL,

    school_id   BIGINT       NOT NULL,
    session_id  BIGINT       NOT NULL,
    class_id    BIGINT       NOT NULL,
    campus_id   BIGINT,

    name        VARCHAR(120) NOT NULL,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_fee_structures_uuid UNIQUE (uuid),

    CONSTRAINT fk_fee_structures_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_fee_structures_session FOREIGN KEY (session_id)
        REFERENCES academic_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_fee_structures_class FOREIGN KEY (class_id)
        REFERENCES school_classes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_fee_structures_campus FOREIGN KEY (campus_id)
        REFERENCES campuses (id) ON DELETE CASCADE
);

CREATE INDEX idx_fee_structures_school ON fee_structures (school_id);
CREATE INDEX idx_fee_structures_lookup ON fee_structures (school_id, session_id, class_id);

-- One structure per class per session per scope. Two partial indexes for the
-- same reason holidays needed them: NULL campus_id means "all campuses", and
-- NULLs do not compare equal in a plain UNIQUE, so the school-wide structure
-- could otherwise be created any number of times.
CREATE UNIQUE INDEX uq_fee_structures_school_wide
    ON fee_structures (school_id, session_id, class_id) WHERE campus_id IS NULL;
CREATE UNIQUE INDEX uq_fee_structures_per_campus
    ON fee_structures (school_id, session_id, class_id, campus_id) WHERE campus_id IS NOT NULL;


-- --------------------------------------------------------------------------
-- fee_structure_items
--
-- One line of a structure: this head, this amount, this often.
-- --------------------------------------------------------------------------
CREATE TABLE fee_structure_items (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid              UUID         NOT NULL,

    school_id         BIGINT       NOT NULL,
    fee_structure_id  BIGINT       NOT NULL,
    fee_head_id       BIGINT       NOT NULL,

    amount            NUMERIC(12,2) NOT NULL,
    frequency         VARCHAR(20)  NOT NULL DEFAULT 'MONTHLY',

    -- Which day of the month the invoice falls due. Clamped to the length of
    -- the month by the service, so 31 does not break February.
    due_day_of_month  SMALLINT     NOT NULL DEFAULT 10,

    created_at        TIMESTAMPTZ  NOT NULL,
    created_by        VARCHAR(100),
    updated_at        TIMESTAMPTZ  NOT NULL,
    updated_by        VARCHAR(100),
    version           BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_fee_structure_items_uuid UNIQUE (uuid),
    -- A head appears at most once in a structure: two "Tuition" lines would
    -- silently double the bill.
    CONSTRAINT uq_fee_structure_items UNIQUE (fee_structure_id, fee_head_id),

    CONSTRAINT fk_fsi_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_fsi_structure FOREIGN KEY (fee_structure_id)
        REFERENCES fee_structures (id) ON DELETE CASCADE,
    CONSTRAINT fk_fsi_head FOREIGN KEY (fee_head_id)
        REFERENCES fee_heads (id) ON DELETE RESTRICT,

    CONSTRAINT ck_fsi_amount CHECK (amount >= 0),
    CONSTRAINT ck_fsi_frequency CHECK (
        frequency IN ('MONTHLY', 'QUARTERLY', 'ANNUAL', 'ONE_TIME')
    ),
    CONSTRAINT ck_fsi_due_day CHECK (due_day_of_month BETWEEN 1 AND 28)
);

CREATE INDEX idx_fsi_school ON fee_structure_items (school_id);
CREATE INDEX idx_fsi_structure ON fee_structure_items (fee_structure_id);


-- --------------------------------------------------------------------------
-- student_concessions  (FEE-3)
--
-- A discount for one student. NULL fee_head_id means every head.
-- --------------------------------------------------------------------------
CREATE TABLE student_concessions (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid             UUID         NOT NULL,

    school_id        BIGINT       NOT NULL,
    student_id       BIGINT       NOT NULL,
    session_id       BIGINT       NOT NULL,
    fee_head_id      BIGINT,

    concession_type  VARCHAR(20)  NOT NULL,
    value            NUMERIC(12,2) NOT NULL,

    -- NOT NULL on purpose. A discount without a recorded reason is how fee
    -- fraud happens; requiring it makes the ledger auditable.
    reason           VARCHAR(255) NOT NULL,
    approved_by      BIGINT,

    valid_from       DATE         NOT NULL,
    valid_to         DATE,

    created_at       TIMESTAMPTZ  NOT NULL,
    created_by       VARCHAR(100),
    updated_at       TIMESTAMPTZ  NOT NULL,
    updated_by       VARCHAR(100),
    version          BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_student_concessions_uuid UNIQUE (uuid),

    CONSTRAINT fk_concessions_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_concessions_student FOREIGN KEY (student_id)
        REFERENCES students (id) ON DELETE CASCADE,
    CONSTRAINT fk_concessions_session FOREIGN KEY (session_id)
        REFERENCES academic_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_concessions_head FOREIGN KEY (fee_head_id)
        REFERENCES fee_heads (id) ON DELETE CASCADE,
    CONSTRAINT fk_concessions_approver FOREIGN KEY (approved_by)
        REFERENCES users (id) ON DELETE SET NULL,

    CONSTRAINT ck_concessions_type CHECK (concession_type IN ('PERCENTAGE', 'FIXED')),
    CONSTRAINT ck_concessions_value CHECK (value >= 0),
    -- A percentage above 100 would produce a negative invoice.
    CONSTRAINT ck_concessions_percentage CHECK (
        concession_type <> 'PERCENTAGE' OR value <= 100
    ),
    CONSTRAINT ck_concessions_dates CHECK (valid_to IS NULL OR valid_to >= valid_from)
);

CREATE INDEX idx_concessions_school ON student_concessions (school_id);
CREATE INDEX idx_concessions_student ON student_concessions (student_id, session_id);


-- --------------------------------------------------------------------------
-- invoices  (FEE-4 .. FEE-7)
-- --------------------------------------------------------------------------
CREATE TABLE invoices (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid             UUID         NOT NULL,

    school_id        BIGINT       NOT NULL,
    student_id       BIGINT       NOT NULL,
    session_id       BIGINT       NOT NULL,
    class_id         BIGINT,
    campus_id        BIGINT,

    -- Human-readable and sequential per school, from number_sequences.
    invoice_number   VARCHAR(30)  NOT NULL,

    -- '2026-09' for monthly, '2026-Q1' for quarterly, '2026' for annual.
    -- A string rather than a date because a billing period is a label the
    -- school reasons about, not an instant.
    billing_period   VARCHAR(20)  NOT NULL,

    issue_date       DATE         NOT NULL,
    due_date         DATE         NOT NULL,

    gross_amount     NUMERIC(12,2) NOT NULL,
    discount_amount  NUMERIC(12,2) NOT NULL DEFAULT 0,
    fine_amount      NUMERIC(12,2) NOT NULL DEFAULT 0,
    net_amount       NUMERIC(12,2) NOT NULL,
    paid_amount      NUMERIC(12,2) NOT NULL DEFAULT 0,
    balance_amount   NUMERIC(12,2) NOT NULL,

    status           VARCHAR(20)  NOT NULL DEFAULT 'ISSUED',

    -- Voided, never deleted.
    voided_at        TIMESTAMPTZ,
    void_reason      VARCHAR(255),

    created_at       TIMESTAMPTZ  NOT NULL,
    created_by       VARCHAR(100),
    updated_at       TIMESTAMPTZ  NOT NULL,
    updated_by       VARCHAR(100),
    version          BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_invoices_uuid UNIQUE (uuid),
    CONSTRAINT uq_invoices_number UNIQUE (school_id, invoice_number),

    -- ============================================================
    -- FEE-5. THE most important constraint in this migration.
    --
    -- One invoice per student per billing period per session. Bulk
    -- generation relies on it: a re-run hits this conflict and skips
    -- instead of billing a parent twice. Getting this wrong is the
    -- kind of bug that loses a customer.
    -- ============================================================
    CONSTRAINT uq_invoices_student_period
        UNIQUE (school_id, student_id, session_id, billing_period),

    CONSTRAINT fk_invoices_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_invoices_student FOREIGN KEY (student_id)
        REFERENCES students (id) ON DELETE RESTRICT,
    CONSTRAINT fk_invoices_session FOREIGN KEY (session_id)
        REFERENCES academic_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_invoices_class FOREIGN KEY (class_id)
        REFERENCES school_classes (id) ON DELETE SET NULL,
    CONSTRAINT fk_invoices_campus FOREIGN KEY (campus_id)
        REFERENCES campuses (id) ON DELETE SET NULL,

    CONSTRAINT ck_invoices_status CHECK (
        status IN ('DRAFT', 'ISSUED', 'PARTIALLY_PAID', 'PAID', 'OVERDUE', 'VOID')
    ),

    -- Derived totals are verified by the database, not trusted from code.
    -- Arithmetic that drifts fails at the INSERT rather than storing a wrong
    -- balance a parent will later argue about.
    CONSTRAINT ck_invoices_net CHECK (
        net_amount = gross_amount - discount_amount + fine_amount
    ),
    CONSTRAINT ck_invoices_balance CHECK (balance_amount = net_amount - paid_amount),
    CONSTRAINT ck_invoices_amounts CHECK (
        gross_amount >= 0 AND discount_amount >= 0 AND fine_amount >= 0
        AND net_amount >= 0 AND paid_amount >= 0
    ),
    -- A discount cannot exceed what is being charged.
    CONSTRAINT ck_invoices_discount CHECK (discount_amount <= gross_amount),
    CONSTRAINT ck_invoices_dates CHECK (due_date >= issue_date)
);

CREATE INDEX idx_invoices_school ON invoices (school_id);
-- Defaulters: unpaid, ordered by how overdue.
CREATE INDEX idx_invoices_defaulters ON invoices (school_id, status, due_date);
CREATE INDEX idx_invoices_student ON invoices (student_id, issue_date DESC);
CREATE INDEX idx_invoices_period ON invoices (school_id, session_id, billing_period);
CREATE INDEX idx_invoices_number_trgm ON invoices USING GIN (invoice_number gin_trgm_ops);


-- --------------------------------------------------------------------------
-- invoice_items
-- --------------------------------------------------------------------------
CREATE TABLE invoice_items (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid             UUID         NOT NULL,

    school_id        BIGINT       NOT NULL,
    invoice_id       BIGINT       NOT NULL,
    fee_head_id      BIGINT,

    -- Copied from the head at generation time, not joined at read time.
    -- Renaming "Tuition" to "Tuition Fee" next year must not retroactively
    -- change what last year's invoices say they charged for.
    description      VARCHAR(150) NOT NULL,

    amount           NUMERIC(12,2) NOT NULL,
    discount_amount  NUMERIC(12,2) NOT NULL DEFAULT 0,
    net_amount       NUMERIC(12,2) NOT NULL,

    created_at       TIMESTAMPTZ  NOT NULL,
    created_by       VARCHAR(100),
    updated_at       TIMESTAMPTZ  NOT NULL,
    updated_by       VARCHAR(100),
    version          BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_invoice_items_uuid UNIQUE (uuid),

    CONSTRAINT fk_invoice_items_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_invoice_items_invoice FOREIGN KEY (invoice_id)
        REFERENCES invoices (id) ON DELETE CASCADE,
    CONSTRAINT fk_invoice_items_head FOREIGN KEY (fee_head_id)
        REFERENCES fee_heads (id) ON DELETE SET NULL,

    CONSTRAINT ck_invoice_items_amounts CHECK (
        amount >= 0 AND discount_amount >= 0 AND net_amount >= 0
        AND discount_amount <= amount
    ),
    CONSTRAINT ck_invoice_items_net CHECK (net_amount = amount - discount_amount)
);

CREATE INDEX idx_invoice_items_school ON invoice_items (school_id);
CREATE INDEX idx_invoice_items_invoice ON invoice_items (invoice_id);


-- --------------------------------------------------------------------------
-- payments  (FEE-8, FEE-10, FEE-12)
-- --------------------------------------------------------------------------
CREATE TABLE payments (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid              UUID         NOT NULL,

    school_id         BIGINT       NOT NULL,
    student_id        BIGINT       NOT NULL,

    receipt_number    VARCHAR(30)  NOT NULL,

    -- Signed on purpose: a reversal carries the negative of what it undoes,
    -- so SUM(amount) over a student is their true net payment without having
    -- to special-case statuses in every report.
    amount            NUMERIC(12,2) NOT NULL,

    method            VARCHAR(20)  NOT NULL,
    reference_number  VARCHAR(80),
    payment_date      DATE         NOT NULL,
    received_by       BIGINT,
    status            VARCHAR(20)  NOT NULL DEFAULT 'COMPLETED',

    -- FEE-12: a reversal is a NEW row pointing at the original. The original
    -- is never edited away, so the audit trail keeps both halves.
    reversal_of_id    BIGINT,
    notes             VARCHAR(500),

    created_at        TIMESTAMPTZ  NOT NULL,
    created_by        VARCHAR(100),
    updated_at        TIMESTAMPTZ  NOT NULL,
    updated_by        VARCHAR(100),
    version           BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_payments_uuid UNIQUE (uuid),
    CONSTRAINT uq_payments_receipt UNIQUE (school_id, receipt_number),

    -- A payment can be reversed at most once. Without this, two concurrent
    -- reversals would both succeed and refund twice.
    CONSTRAINT uq_payments_reversal UNIQUE (reversal_of_id),

    CONSTRAINT fk_payments_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_payments_student FOREIGN KEY (student_id)
        REFERENCES students (id) ON DELETE RESTRICT,
    CONSTRAINT fk_payments_received_by FOREIGN KEY (received_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_payments_reversal FOREIGN KEY (reversal_of_id)
        REFERENCES payments (id) ON DELETE RESTRICT,

    CONSTRAINT ck_payments_method CHECK (
        method IN ('CASH', 'CHEQUE', 'BANK_TRANSFER', 'CARD', 'ONLINE', 'WALLET')
    ),
    CONSTRAINT ck_payments_status CHECK (
        status IN ('COMPLETED', 'PENDING', 'FAILED', 'REVERSED')
    ),
    -- A normal payment is strictly positive; a reversal is strictly negative.
    -- A zero-amount payment is meaningless and would produce a receipt for
    -- nothing.
    CONSTRAINT ck_payments_amount_sign CHECK (
        (reversal_of_id IS NULL AND amount > 0)
        OR (reversal_of_id IS NOT NULL AND amount < 0)
    )
);

CREATE INDEX idx_payments_school ON payments (school_id);
CREATE INDEX idx_payments_student ON payments (student_id, payment_date DESC);
CREATE INDEX idx_payments_date ON payments (school_id, payment_date);
CREATE INDEX idx_payments_receipt_trgm ON payments USING GIN (receipt_number gin_trgm_ops);


-- --------------------------------------------------------------------------
-- payment_allocations  (FEE-9)
--
-- A payment is not "for an invoice"; it is distributed across invoices. That
-- is what makes partial payments and one-payment-many-invoices work, and it
-- is why this is a table rather than an invoice_id column on payments.
-- --------------------------------------------------------------------------
CREATE TABLE payment_allocations (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid              UUID         NOT NULL,

    school_id         BIGINT       NOT NULL,
    payment_id        BIGINT       NOT NULL,
    invoice_id        BIGINT       NOT NULL,

    -- Signed to match its payment, so a reversal's allocations subtract.
    allocated_amount  NUMERIC(12,2) NOT NULL,

    created_at        TIMESTAMPTZ  NOT NULL,
    created_by        VARCHAR(100),
    updated_at        TIMESTAMPTZ  NOT NULL,
    updated_by        VARCHAR(100),
    version           BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_payment_allocations_uuid UNIQUE (uuid),
    -- One allocation row per payment-invoice pair; the service sums rather
    -- than inserting the same pair twice.
    CONSTRAINT uq_payment_allocations UNIQUE (payment_id, invoice_id),

    CONSTRAINT fk_alloc_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_alloc_payment FOREIGN KEY (payment_id)
        REFERENCES payments (id) ON DELETE CASCADE,
    CONSTRAINT fk_alloc_invoice FOREIGN KEY (invoice_id)
        REFERENCES invoices (id) ON DELETE RESTRICT,

    CONSTRAINT ck_alloc_amount CHECK (allocated_amount <> 0)
);

CREATE INDEX idx_alloc_school ON payment_allocations (school_id);
CREATE INDEX idx_alloc_payment ON payment_allocations (payment_id);
CREATE INDEX idx_alloc_invoice ON payment_allocations (invoice_id);


-- --------------------------------------------------------------------------
-- expenses
--
-- The other side of the simple ledger (assumption A5, confirmed at the start
-- of Phase 10). Deliberately NOT double-entry: there is no chart of accounts
-- and no journal. Schools in this market ask "what came in, what went out",
-- and a posting layer can be added on top later without rewriting billing.
-- --------------------------------------------------------------------------
CREATE TABLE expenses (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID         NOT NULL,

    school_id       BIGINT       NOT NULL,
    campus_id       BIGINT,

    category        VARCHAR(60)  NOT NULL,
    description     VARCHAR(255) NOT NULL,
    amount          NUMERIC(12,2) NOT NULL,
    expense_date    DATE         NOT NULL,
    payment_method  VARCHAR(20)  NOT NULL DEFAULT 'CASH',
    vendor          VARCHAR(150),
    reference_number VARCHAR(80),
    recorded_by     BIGINT,

    created_at      TIMESTAMPTZ  NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ  NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_expenses_uuid UNIQUE (uuid),

    CONSTRAINT fk_expenses_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_expenses_campus FOREIGN KEY (campus_id)
        REFERENCES campuses (id) ON DELETE SET NULL,
    CONSTRAINT fk_expenses_recorded_by FOREIGN KEY (recorded_by)
        REFERENCES users (id) ON DELETE SET NULL,

    CONSTRAINT ck_expenses_amount CHECK (amount > 0),
    CONSTRAINT ck_expenses_method CHECK (
        payment_method IN ('CASH', 'CHEQUE', 'BANK_TRANSFER', 'CARD', 'ONLINE', 'WALLET')
    )
);

CREATE INDEX idx_expenses_school ON expenses (school_id);
CREATE INDEX idx_expenses_date ON expenses (school_id, expense_date);
CREATE INDEX idx_expenses_category ON expenses (school_id, category);


-- ==========================================================================
-- Row-level security: the same four steps every tenant table gets.
-- ==========================================================================
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY[
        'fee_heads', 'fee_structures', 'fee_structure_items', 'student_concessions',
        'invoices', 'invoice_items', 'payments', 'payment_allocations', 'expenses'
    ]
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
