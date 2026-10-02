-- ==========================================================================
-- V25 -- How much late fee was waived (STEP 2D-b, the discounts report).
--
-- Waiving a late fee sets fine_amount to zero (V19, ck_invoices_fine_waiver),
-- so until now the amount given up was lost. It is kept from here on, so the
-- discounts report can total it. Waivers before this migration stay NULL:
-- the amount was never recorded and is not guessed.
-- ==========================================================================

ALTER TABLE invoices
    ADD COLUMN fine_waived_amount NUMERIC(12,2),
    ADD CONSTRAINT ck_invoices_fine_waived_amount CHECK (
        fine_waived_amount IS NULL OR (fine_waived AND fine_waived_amount > 0)
    );
