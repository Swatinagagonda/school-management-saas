-- ==========================================================================
-- V91 -- Bus tracking, step T1 (owner, 2026-12-24): buses, routes, stops,
-- and which stop each child uses.
--
-- transport_buses: the school's buses: number, seats, driver (a staff
-- member), attendant. transport_routes: a named route with its bus and its
-- morning and evening start times. transport_stops: a route's stops in order,
-- each a name and a pin on the map (latitude, longitude) with its own
-- morning and evening times. Only stop names are ever shown to families,
-- never a child's home address (DPDP). student_transport: each child's route
-- and stop (one at a time).
--
-- Live locations, trips and boarding come in T2; parents' view in T3.
--
-- One new permission, approved by the owner: transport:manage (buses,
-- routes, stops and assignments). The Principal and the School Admin roles
-- hold it; for an admin it sits under its own switch "Transport", off until
-- the principal turns it on (Admin access).
--
-- New tables only; nothing existing changes. The school wall on all four;
-- the campus limit on buses and routes by their campus (a branch admin's own
-- campus is filled in, as on students), on stops through their route, and on
-- assignments through the student.
-- ==========================================================================

INSERT INTO permissions (code, resource, action, description) VALUES
    ('transport:manage', 'transport', 'manage', 'Buses, routes, stops and which stop each child uses')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code IN ('PRINCIPAL', 'SCHOOL_ADMIN')
  AND p.code = 'transport:manage'
ON CONFLICT DO NOTHING;

CREATE TABLE transport_buses (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,
    school_id       BIGINT        NOT NULL,
    campus_id       BIGINT,

    bus_number      VARCHAR(20)   NOT NULL,
    seats           SMALLINT      NOT NULL,
    driver_id       BIGINT,
    attendant_name  VARCHAR(120),
    attendant_phone VARCHAR(30),
    active          BOOLEAN       NOT NULL DEFAULT TRUE,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_transport_buses_uuid UNIQUE (uuid),
    CONSTRAINT fk_transport_buses_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_transport_buses_campus FOREIGN KEY (campus_id) REFERENCES campuses (id) ON DELETE SET NULL,
    CONSTRAINT fk_transport_buses_driver FOREIGN KEY (driver_id) REFERENCES staff (id) ON DELETE SET NULL,
    CONSTRAINT ck_transport_buses_number CHECK (btrim(bus_number) <> ''),
    CONSTRAINT ck_transport_buses_seats CHECK (seats BETWEEN 1 AND 120)
);

CREATE UNIQUE INDEX uq_transport_buses_number ON transport_buses (school_id, lower(btrim(bus_number)));

CREATE TABLE transport_routes (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,
    school_id       BIGINT        NOT NULL,
    campus_id       BIGINT,

    name            VARCHAR(80)   NOT NULL,
    bus_id          BIGINT,
    morning_start   TIME,
    evening_start   TIME,
    active          BOOLEAN       NOT NULL DEFAULT TRUE,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_transport_routes_uuid UNIQUE (uuid),
    CONSTRAINT fk_transport_routes_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_transport_routes_campus FOREIGN KEY (campus_id) REFERENCES campuses (id) ON DELETE SET NULL,
    CONSTRAINT fk_transport_routes_bus FOREIGN KEY (bus_id) REFERENCES transport_buses (id) ON DELETE SET NULL,
    CONSTRAINT ck_transport_routes_name CHECK (btrim(name) <> '')
);

CREATE UNIQUE INDEX uq_transport_routes_name ON transport_routes (school_id, lower(btrim(name)));
CREATE INDEX idx_transport_routes_bus ON transport_routes (bus_id);

CREATE TABLE transport_stops (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,
    school_id       BIGINT        NOT NULL,
    route_id        BIGINT        NOT NULL,

    position        SMALLINT      NOT NULL,
    name            VARCHAR(80)   NOT NULL,
    latitude        NUMERIC(9, 6) NOT NULL,
    longitude       NUMERIC(9, 6) NOT NULL,
    morning_time    TIME,
    evening_time    TIME,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_transport_stops_uuid UNIQUE (uuid),
    CONSTRAINT fk_transport_stops_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_transport_stops_route FOREIGN KEY (route_id) REFERENCES transport_routes (id) ON DELETE CASCADE,
    CONSTRAINT ck_transport_stops_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_transport_stops_position CHECK (position BETWEEN 1 AND 100),
    -- Within India's bounding box, give or take: a pin dropped in the sea off Africa is a mistake.
    CONSTRAINT ck_transport_stops_place CHECK (latitude BETWEEN 6 AND 38 AND longitude BETWEEN 68 AND 98)
);

CREATE INDEX idx_transport_stops_route ON transport_stops (route_id, position);

CREATE TABLE student_transport (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,
    school_id       BIGINT        NOT NULL,

    student_id      BIGINT        NOT NULL,
    route_id        BIGINT        NOT NULL,
    stop_id         BIGINT        NOT NULL,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_student_transport_uuid UNIQUE (uuid),
    CONSTRAINT uq_student_transport_student UNIQUE (student_id),
    CONSTRAINT fk_student_transport_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_transport_student FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_transport_route FOREIGN KEY (route_id) REFERENCES transport_routes (id) ON DELETE CASCADE,
    -- A stop with children on it cannot be deleted by accident; the app says who to move first.
    CONSTRAINT fk_student_transport_stop FOREIGN KEY (stop_id) REFERENCES transport_stops (id)
);

CREATE INDEX idx_student_transport_route ON student_transport (route_id, stop_id);

-- The school wall on all four.
ALTER TABLE transport_buses ENABLE ROW LEVEL SECURITY;
ALTER TABLE transport_buses FORCE ROW LEVEL SECURITY;
ALTER TABLE transport_routes ENABLE ROW LEVEL SECURITY;
ALTER TABLE transport_routes FORCE ROW LEVEL SECURITY;
ALTER TABLE transport_stops ENABLE ROW LEVEL SECURITY;
ALTER TABLE transport_stops FORCE ROW LEVEL SECURITY;
ALTER TABLE student_transport ENABLE ROW LEVEL SECURITY;
ALTER TABLE student_transport FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON transport_buses
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
CREATE POLICY tenant_isolation ON transport_routes
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
CREATE POLICY tenant_isolation ON transport_stops
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
CREATE POLICY tenant_isolation ON student_transport
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

-- The campus limit.
CREATE POLICY campus_limit ON transport_buses AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());
CREATE POLICY campus_limit ON transport_routes AS RESTRICTIVE
    USING      (current_campus() IS NULL OR campus_id = current_campus())
    WITH CHECK (current_campus() IS NULL OR campus_id = current_campus());
CREATE POLICY campus_limit ON transport_stops AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM transport_routes r WHERE r.id = transport_stops.route_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM transport_routes r WHERE r.id = transport_stops.route_id));
CREATE POLICY campus_limit ON student_transport AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_transport.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_transport.student_id));

CREATE TRIGGER trg_transport_buses_campus_default BEFORE INSERT ON transport_buses
    FOR EACH ROW EXECUTE FUNCTION campus_default();
CREATE TRIGGER trg_transport_routes_campus_default BEFORE INSERT ON transport_routes
    FOR EACH ROW EXECUTE FUNCTION campus_default();
