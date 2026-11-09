-- ==========================================================================
-- V59 -- Rebuilding the demo school (owner, 2026-11-09).
--
-- demo_ready_at: set when a demo copy is fully built. The demo sign-in opens
-- only the newest ready copy, so a copy being built is never shown, and if a
-- build fails the previous copy stays live.
--
-- demo_builds: the history of every rebuild and every cleanup, with how many
-- copies a cleanup deleted. At most one row is RUNNING at a time: that is
-- the lock that lets only one rebuild run.
--
-- And a guard: a school that is not marked demo is never deleted, except in
-- its first hour (registration removes a half-made school when it fails).
-- ==========================================================================

ALTER TABLE schools ADD COLUMN demo_ready_at TIMESTAMPTZ;
ALTER TABLE schools ADD CONSTRAINT ck_schools_ready_only_demo CHECK (demo_ready_at IS NULL OR is_demo);

CREATE TABLE demo_builds (
    id             BIGSERIAL     PRIMARY KEY,
    kind           VARCHAR(20)   NOT NULL,
    status         VARCHAR(20)   NOT NULL,
    started_by     VARCHAR(20)   NOT NULL,
    done_by        VARCHAR(200),
    started_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    finished_at    TIMESTAMPTZ,
    -- No foreign key: a demo copy is deleted later, its history stays.
    school_id      BIGINT,
    demo_id        VARCHAR(20),
    deleted_count  INTEGER,
    detail         TEXT,

    CONSTRAINT ck_demo_builds_kind CHECK (kind IN ('REBUILD', 'CLEANUP')),
    CONSTRAINT ck_demo_builds_status CHECK (status IN ('RUNNING', 'DONE', 'FAILED', 'REFUSED')),
    CONSTRAINT ck_demo_builds_started_by CHECK (started_by IN ('NIGHTLY', 'BY_HAND', 'TEST'))
);

-- Only one rebuild at a time.
CREATE UNIQUE INDEX uq_demo_builds_one_running ON demo_builds ((true)) WHERE status = 'RUNNING';
CREATE INDEX idx_demo_builds_started ON demo_builds (started_at DESC);

CREATE FUNCTION schools_guard_delete() RETURNS trigger AS $$
BEGIN
    IF NOT OLD.is_demo AND OLD.created_at < now() - INTERVAL '1 hour' THEN
        RAISE EXCEPTION 'A school that is not a demo school is never deleted';
    END IF;
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_schools_guard_delete BEFORE DELETE ON schools
    FOR EACH ROW EXECUTE FUNCTION schools_guard_delete();
