-- ==========================================================================
-- V69 -- "Admin of": a school admin's campus (owner, 2026-12-01).
--
-- Stores the campus only. NULL is "All campuses", which every admin has
-- today, so nothing changes until the principal chooses a campus. A campus
-- that still has an admin cannot be deleted (it would quietly turn a branch
-- admin into an "All campuses" one); a campus is closed, not deleted, in
-- the app anyway.
-- ==========================================================================

ALTER TABLE admin_access ADD COLUMN campus_id BIGINT;

ALTER TABLE admin_access
    ADD CONSTRAINT fk_admin_access_campus FOREIGN KEY (campus_id) REFERENCES campuses (id) ON DELETE RESTRICT;

CREATE INDEX idx_admin_access_campus ON admin_access (campus_id);
