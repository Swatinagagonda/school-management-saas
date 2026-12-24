-- ==========================================================================
-- V92 -- Bus tracking, step T2 (owner, 2026-12-24): the driver's trips.
--
-- A new system role, Driver, approved by the owner, with one new permission,
-- transport:drive (the driver's own trip screen), and notice:read. The office
-- gives a driver a sign-in as for any staff member. A driver sees only the
-- buses they drive.
--
-- transport_trips: one trip of a bus on a route, morning or evening, from
-- start to end; at most one running trip per bus. The last point seen is kept
-- on the trip, for the live views to come (T3, T5).
-- transport_locations: the points the driver's phone sends while a trip runs,
-- deleted after 30 days by a nightly job.
-- transport_boarding: when each child boarded and was dropped on a trip.
-- Trips are deleted after 90 days, their boarding ticks and points with them.
-- transport_driver_notices: when a driver agreed to the notice that their
-- phone sends the bus's location during trips (DPDP Act, 2023), once each.
--
-- New tables only, besides the role and permission rows. The school wall on
-- all four; the campus limit through the bus (trips), the trip (points and
-- boarding) and the staff member (notices).
-- ==========================================================================

INSERT INTO permissions (code, resource, action, description) VALUES
    ('transport:drive', 'transport', 'drive', 'The driver''s own trip screen: start and end trips, send the bus''s location, tick children')
ON CONFLICT (code) DO NOTHING;

INSERT INTO roles (code, name, description, is_system, created_at, updated_at, created_by, updated_by) VALUES
    ('DRIVER', 'Driver', 'Drives a school bus: starts and ends trips and ticks children on and off. Nothing else.', TRUE,
     NOW(), NOW(), 'system', 'system')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'DRIVER'
  AND p.code IN ('transport:drive', 'notice:read')
ON CONFLICT DO NOTHING;

CREATE TABLE transport_trips (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,
    school_id       BIGINT        NOT NULL,

    bus_id          BIGINT        NOT NULL,
    route_id        BIGINT        NOT NULL,
    driver_id       BIGINT        NOT NULL,
    direction       VARCHAR(8)    NOT NULL,
    started_at      TIMESTAMPTZ   NOT NULL,
    ended_at        TIMESTAMPTZ,
    end_reason      VARCHAR(10),
    last_seen_at    TIMESTAMPTZ,
    last_latitude   NUMERIC(9, 6),
    last_longitude  NUMERIC(9, 6),

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_transport_trips_uuid UNIQUE (uuid),
    CONSTRAINT fk_transport_trips_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_transport_trips_bus FOREIGN KEY (bus_id) REFERENCES transport_buses (id) ON DELETE CASCADE,
    CONSTRAINT fk_transport_trips_route FOREIGN KEY (route_id) REFERENCES transport_routes (id) ON DELETE CASCADE,
    CONSTRAINT fk_transport_trips_driver FOREIGN KEY (driver_id) REFERENCES staff (id) ON DELETE CASCADE,
    CONSTRAINT ck_transport_trips_direction CHECK (direction IN ('MORNING', 'EVENING')),
    CONSTRAINT ck_transport_trips_end CHECK (
        (ended_at IS NULL AND end_reason IS NULL)
        OR (ended_at IS NOT NULL AND end_reason IN ('ENDED', 'NO_SIGNAL') AND ended_at >= started_at))
);

-- One running trip per bus.
CREATE UNIQUE INDEX uq_transport_trips_running ON transport_trips (bus_id) WHERE ended_at IS NULL;
CREATE INDEX idx_transport_trips_started ON transport_trips (school_id, started_at);

CREATE TABLE transport_locations (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id       BIGINT        NOT NULL,
    trip_id         BIGINT        NOT NULL,
    recorded_at     TIMESTAMPTZ   NOT NULL,
    latitude        NUMERIC(9, 6) NOT NULL,
    longitude       NUMERIC(9, 6) NOT NULL,
    accuracy_m      SMALLINT,
    speed_kmh       SMALLINT,

    CONSTRAINT fk_transport_locations_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_transport_locations_trip FOREIGN KEY (trip_id) REFERENCES transport_trips (id) ON DELETE CASCADE,
    CONSTRAINT ck_transport_locations_place CHECK (latitude BETWEEN 6 AND 38 AND longitude BETWEEN 68 AND 98)
);

CREATE INDEX idx_transport_locations_trip ON transport_locations (trip_id, recorded_at);
CREATE INDEX idx_transport_locations_age ON transport_locations (school_id, recorded_at);

CREATE TABLE transport_boarding (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id       BIGINT        NOT NULL,
    trip_id         BIGINT        NOT NULL,
    student_id      BIGINT        NOT NULL,
    boarded_at      TIMESTAMPTZ,
    dropped_at      TIMESTAMPTZ,

    CONSTRAINT uq_transport_boarding UNIQUE (trip_id, student_id),
    CONSTRAINT fk_transport_boarding_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_transport_boarding_trip FOREIGN KEY (trip_id) REFERENCES transport_trips (id) ON DELETE CASCADE,
    CONSTRAINT fk_transport_boarding_student FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE CASCADE
);

CREATE TABLE transport_driver_notices (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id       BIGINT        NOT NULL,
    staff_id        BIGINT        NOT NULL,
    notice_version  VARCHAR(30)   NOT NULL,
    agreed_at       TIMESTAMPTZ   NOT NULL,

    CONSTRAINT uq_transport_driver_notices_staff UNIQUE (staff_id),
    CONSTRAINT fk_transport_driver_notices_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_transport_driver_notices_staff FOREIGN KEY (staff_id) REFERENCES staff (id) ON DELETE CASCADE
);

ALTER TABLE transport_trips ENABLE ROW LEVEL SECURITY;
ALTER TABLE transport_trips FORCE ROW LEVEL SECURITY;
ALTER TABLE transport_locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE transport_locations FORCE ROW LEVEL SECURITY;
ALTER TABLE transport_boarding ENABLE ROW LEVEL SECURITY;
ALTER TABLE transport_boarding FORCE ROW LEVEL SECURITY;
ALTER TABLE transport_driver_notices ENABLE ROW LEVEL SECURITY;
ALTER TABLE transport_driver_notices FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON transport_trips
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
CREATE POLICY tenant_isolation ON transport_locations
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
CREATE POLICY tenant_isolation ON transport_boarding
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
CREATE POLICY tenant_isolation ON transport_driver_notices
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

CREATE POLICY campus_limit ON transport_trips AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM transport_buses b WHERE b.id = transport_trips.bus_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM transport_buses b WHERE b.id = transport_trips.bus_id));
CREATE POLICY campus_limit ON transport_locations AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM transport_trips t WHERE t.id = transport_locations.trip_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM transport_trips t WHERE t.id = transport_locations.trip_id));
CREATE POLICY campus_limit ON transport_boarding AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM transport_trips t WHERE t.id = transport_boarding.trip_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM transport_trips t WHERE t.id = transport_boarding.trip_id));
CREATE POLICY campus_limit ON transport_driver_notices AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM staff s WHERE s.id = transport_driver_notices.staff_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM staff s WHERE s.id = transport_driver_notices.staff_id));
