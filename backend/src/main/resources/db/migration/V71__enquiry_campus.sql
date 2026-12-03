-- ==========================================================================
-- V71 -- A campus on admission enquiries (owner, 2026-12-01), with the same
-- campus rule as students and staff (V70).
--
-- A branch admin sees only their campus's enquiries. An enquiry with no
-- campus (every enquiry today, and any taken without one) is seen only by
-- those who see every campus: the principal, the Super Admin and "All
-- campuses" admins. An enquiry a branch admin records goes into their campus.
-- ==========================================================================

ALTER TABLE admission_enquiries ADD COLUMN campus_id BIGINT;

ALTER TABLE admission_enquiries
    ADD CONSTRAINT fk_admission_enquiries_campus FOREIGN KEY (campus_id) REFERENCES campuses (id) ON DELETE SET NULL;

CREATE INDEX idx_admission_enquiries_campus ON admission_enquiries (campus_id);

CREATE POLICY campus_limit ON admission_enquiries AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());

CREATE TRIGGER trg_admission_enquiries_campus_default BEFORE INSERT ON admission_enquiries
    FOR EACH ROW EXECUTE FUNCTION campus_default();
