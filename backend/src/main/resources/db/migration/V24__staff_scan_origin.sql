-- ==========================================================================
-- V24 -- Where each scanned check-in came from (Phase 16 review, finding 3).
--
-- The location check trusts the position the scanning phone reports, and a
-- phone can be made to report anywhere. Recording what each scan presented
-- -- the address it arrived from, the position and accuracy the phone gave,
-- how far that is from school, and which check let it through -- lets the
-- school see an odd pattern afterwards. This is the gate phone's position,
-- not a staff member's own phone.
--
-- Days marked by hand, and scans before this migration, have none of it.
-- ==========================================================================

ALTER TABLE staff_attendance
    ADD COLUMN scan_address     VARCHAR(45),
    ADD COLUMN scan_latitude    NUMERIC(9,6),
    ADD COLUMN scan_longitude   NUMERIC(9,6),
    ADD COLUMN scan_accuracy_m  INTEGER,
    ADD COLUMN scan_distance_m  INTEGER,
    ADD COLUMN scan_check       VARCHAR(10),
    ADD CONSTRAINT ck_staff_attendance_scan_check
        CHECK (scan_check IS NULL OR scan_check IN ('NETWORK', 'LOCATION', 'NONE')),
    ADD CONSTRAINT ck_staff_attendance_scan_numbers
        CHECK ((scan_accuracy_m IS NULL OR scan_accuracy_m >= 0)
           AND (scan_distance_m IS NULL OR scan_distance_m >= 0));
