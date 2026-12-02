-- ==========================================================================
-- V73 -- The campus limit, step 4 of the branch admin plan: fees and money
-- (owner, 2026-12-01). The same central rule as V70 and V72: nothing changes
-- unless the request belongs to an admin of one campus.
--
-- What a branch admin sees:
--   * Fee bills, payments (receipts, reversals), online payments and
--     concessions of their campus's students, through the student; the lines
--     of a bill, the parts of a payment and payment links through the bill
--     or payment.
--   * Fee structures of their campus and the school-wide ones; they cannot
--     change a school-wide one, and one they add goes into their campus.
--   * Expenses of their campus only. An expense with no campus is the whole
--     school's and is hidden from them, as people with no campus are. An
--     expense they record goes into their campus.
--   * Salary slips of their campus's staff, through the staff member.
-- Every total is a sum over these tables, so the dashboard's money, the daily
-- collection, the day's cash and every money report count their campus only.
-- ==========================================================================

-- Through the student.
CREATE POLICY campus_limit ON invoices AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = invoices.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = invoices.student_id));
CREATE POLICY campus_limit ON payments AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = payments.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = payments.student_id));
CREATE POLICY campus_limit ON online_payments AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = online_payments.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = online_payments.student_id));
CREATE POLICY campus_limit ON student_concessions AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_concessions.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_concessions.student_id));

-- Through the bill or the payment.
CREATE POLICY campus_limit ON invoice_items AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM invoices i WHERE i.id = invoice_items.invoice_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM invoices i WHERE i.id = invoice_items.invoice_id));
CREATE POLICY campus_limit ON payment_allocations AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM payments p WHERE p.id = payment_allocations.payment_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM payments p WHERE p.id = payment_allocations.payment_id));
CREATE POLICY campus_limit ON payment_link_attempts AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM invoices i WHERE i.id = payment_link_attempts.invoice_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM invoices i WHERE i.id = payment_link_attempts.invoice_id));

-- Fee structures: their campus, or school-wide (no campus); the same rule as classes.
CREATE POLICY campus_limit ON fee_structures AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());
CREATE TRIGGER trg_fee_structures_campus_default BEFORE INSERT ON fee_structures
    FOR EACH ROW EXECUTE FUNCTION campus_default();
CREATE POLICY campus_limit ON fee_structure_items AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM fee_structures f WHERE f.id = fee_structure_items.fee_structure_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM fee_structures f WHERE f.id = fee_structure_items.fee_structure_id
                                                    AND f.campus_id = current_campus()));

-- Expenses: their campus only.
CREATE POLICY campus_limit ON expenses AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());
CREATE TRIGGER trg_expenses_campus_default BEFORE INSERT ON expenses
    FOR EACH ROW EXECUTE FUNCTION campus_default();

-- Salary: through the staff member; a slip's lines through the slip.
CREATE POLICY campus_limit ON salary_slips AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM staff s WHERE s.id = salary_slips.staff_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM staff s WHERE s.id = salary_slips.staff_id));
CREATE POLICY campus_limit ON salary_slip_lines AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM salary_slips sl WHERE sl.id = salary_slip_lines.slip_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM salary_slips sl WHERE sl.id = salary_slip_lines.slip_id));
