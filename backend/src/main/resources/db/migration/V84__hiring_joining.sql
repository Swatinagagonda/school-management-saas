-- ==========================================================================
-- V84 -- Staff hiring, step H3 (owner, 2026-12-16): joining.
--
-- A candidate who joins becomes a staff record in one step, once only. The
-- candidate keeps a link to the staff record made: one candidate per staff
-- record (unique), and Joined exactly when the link is there. Joining is only
-- from Offer sent (owner, 2026-12-16), so an offer letter always comes first;
-- the service checks that.
--
-- The "Joined exactly when linked" rule is added NOT VALID: it holds for every
-- row written from now on. Before this step nothing could make a candidate
-- Joined (H1 refused it), so no real school has an older Joined row without a
-- staff record; only test data could.
--
-- No new table and no new permission. The school wall and the campus limit on
-- hiring_candidates (V82) are unchanged.
-- ==========================================================================

ALTER TABLE hiring_candidates ADD COLUMN staff_id BIGINT;

ALTER TABLE hiring_candidates
    ADD CONSTRAINT fk_hiring_candidates_staff FOREIGN KEY (staff_id) REFERENCES staff (id) ON DELETE RESTRICT;

ALTER TABLE hiring_candidates
    ADD CONSTRAINT uq_hiring_candidates_staff UNIQUE (staff_id);

ALTER TABLE hiring_candidates
    ADD CONSTRAINT ck_hiring_candidates_joined CHECK ((stage = 'JOINED') = (staff_id IS NOT NULL)) NOT VALID;
