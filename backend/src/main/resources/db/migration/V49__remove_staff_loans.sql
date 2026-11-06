-- ==========================================================================
-- V49 -- Staff loans removed (owner, 2026-11-07: "delete it completely").
--
-- The loans, their repayments by hand and their skipped months are deleted
-- for good, with the link from salary slip lines to a loan. A slip line that
-- repaid a loan stays on its slip as an ordinary deduction, with its label
-- and amount, so issued and paid slips keep their printed figures. Money a
-- loan handed over stays in the accounts as an expense ("Staff loans"):
-- that money did leave the school. The loan:approve permission goes too.
-- ==========================================================================

ALTER TABLE salary_slip_lines DROP COLUMN loan_id CASCADE;

DROP TABLE staff_loan_skips CASCADE;
DROP TABLE staff_loan_repayments CASCADE;
DROP TABLE staff_loans CASCADE;

DELETE FROM role_permissions
WHERE permission_id IN (SELECT id FROM permissions WHERE code = 'loan:approve');
DELETE FROM permissions WHERE code = 'loan:approve';
