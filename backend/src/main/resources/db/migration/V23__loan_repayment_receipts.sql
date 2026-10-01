-- ==========================================================================
-- V23 -- A receipt number for each loan repayment made by hand.
--
-- The receipt prints like a fee receipt, so it needs a number like one:
-- "LR-2026-000001", from the school's own counter (number_sequences, key
-- LOAN_RECEIPT), the same way fee receipts are numbered.
--
-- Repayments recorded before this migration are numbered here, in the order
-- they were recorded, and the counter starts after them.
-- ==========================================================================

ALTER TABLE staff_loan_repayments ADD COLUMN receipt_number VARCHAR(30);

UPDATE staff_loan_repayments r
   SET receipt_number = n.num
  FROM (
        SELECT id,
               'LR-' || to_char(created_at, 'YYYY') || '-'
                   || lpad((row_number() OVER (PARTITION BY school_id ORDER BY id))::text, 6, '0') AS num
          FROM staff_loan_repayments
       ) n
 WHERE r.id = n.id;

INSERT INTO number_sequences (school_id, sequence_key, prefix, current_value)
SELECT school_id, 'LOAN_RECEIPT', 'LR', COUNT(*)
  FROM staff_loan_repayments
 GROUP BY school_id
ON CONFLICT (school_id, sequence_key)
DO UPDATE SET current_value = GREATEST(number_sequences.current_value, EXCLUDED.current_value);

ALTER TABLE staff_loan_repayments ALTER COLUMN receipt_number SET NOT NULL;
ALTER TABLE staff_loan_repayments
    ADD CONSTRAINT uq_staff_loan_repayments_receipt UNIQUE (school_id, receipt_number);
