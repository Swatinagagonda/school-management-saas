-- ==========================================================================
-- V30 -- An invoice's balance never goes below zero.
--
-- Until now only the application kept it so: payments are refused beyond
-- the balance, a late fee is never lowered below what was paid, a waiver is
-- refused once part of the fine is paid, and every payment locks the
-- student's invoices before reading a balance (the counter and online at the
-- same moment). This makes the database refuse it too, whatever writes.
--
-- balance_amount = net_amount - paid_amount (V10, ck_invoices_balance), so
-- this is the same as "never paid more than is owed". Checked against every
-- existing row as it is added (no NOT VALID): if any row breaks it, the
-- migration stops, rather than leaving an overpaid invoice unexplained.
-- Checked before adding: no local or test invoice breaks it (2026-10-09).
-- ==========================================================================

ALTER TABLE invoices
    ADD CONSTRAINT ck_invoices_balance_not_negative CHECK (balance_amount >= 0);
