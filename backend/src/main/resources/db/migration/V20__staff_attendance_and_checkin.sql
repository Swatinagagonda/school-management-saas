-- ==========================================================================
-- V20 -- Staff attendance, and checking in by QR card.
--
-- Owner decision, 2026-09-29: staff check in by showing their ID card's QR
-- code to an administrator's phone. Students stay on the manual register.
--
--   1. staff.checkin_token: what the QR code on a staff ID card carries. A
--      random 128-bit value, never the employee number or the database id,
--      so a card cannot be guessed or forged from someone's details. Issuing
--      a new card replaces it and the old card stops working at once.
--
--   2. staff_attendance: one row per staff member per day, marked by a scan
--      or by hand. The manual screen stays as the fallback.
--
--   3. staff_checkin_settings: when "late" starts, and the proxy-attendance
--      checks -- the scanning phone must be on the school's network or within
--      a distance of the school.
--
--   4. Two permissions: staff_attendance:read and staff_attendance:mark.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- The card token.
--
-- Existing staff get one now. gen_random_uuid() draws on PostgreSQL's strong
-- random source; its 122 random bits, written as 32 hex characters, are the
-- same shape the application issues. Unique across all schools, so a token
-- identifies one card however it is looked up.
-- --------------------------------------------------------------------------
ALTER TABLE staff ADD COLUMN checkin_token VARCHAR(64);
UPDATE staff SET checkin_token = replace(gen_random_uuid()::text, '-', '') WHERE checkin_token IS NULL;
ALTER TABLE staff ALTER COLUMN checkin_token SET NOT NULL;
ALTER TABLE staff ADD CONSTRAINT uq_staff_checkin_token UNIQUE (checkin_token);


-- --------------------------------------------------------------------------
-- staff_attendance
--
-- check_in_at is the moment of the scan (or NULL for a register marked by
-- hand). source says which, so a report can tell a card scan from an entry.
-- --------------------------------------------------------------------------
CREATE TABLE staff_attendance (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid             UUID         NOT NULL,
    school_id        BIGINT       NOT NULL,
    staff_id         BIGINT       NOT NULL,
    attendance_date  DATE         NOT NULL,
    status           VARCHAR(10)  NOT NULL,
    check_in_at      TIMESTAMPTZ,
    source           VARCHAR(10)  NOT NULL,
    marked_by        BIGINT,
    remarks          VARCHAR(255),

    created_at       TIMESTAMPTZ  NOT NULL,
    created_by       VARCHAR(100),
    updated_at       TIMESTAMPTZ  NOT NULL,
    updated_by       VARCHAR(100),
    version          BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_staff_attendance_uuid UNIQUE (uuid),
    -- One row per person per day: two scans at the gate cannot make two.
    CONSTRAINT uq_staff_attendance_day UNIQUE (school_id, staff_id, attendance_date),

    CONSTRAINT fk_staff_attendance_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_attendance_staff FOREIGN KEY (staff_id)
        REFERENCES staff (id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_attendance_marker FOREIGN KEY (marked_by)
        REFERENCES users (id) ON DELETE SET NULL,

    CONSTRAINT ck_staff_attendance_status CHECK (
        status IN ('PRESENT', 'LATE', 'HALF_DAY', 'ABSENT', 'LEAVE')
    ),
    CONSTRAINT ck_staff_attendance_source CHECK (source IN ('QR', 'MANUAL'))
);

CREATE INDEX idx_staff_attendance_day ON staff_attendance (school_id, attendance_date);
CREATE INDEX idx_staff_attendance_staff ON staff_attendance (staff_id, attendance_date DESC);


-- --------------------------------------------------------------------------
-- staff_checkin_settings
--
-- A school with no row uses the defaults: late after 09:15, no location or
-- network check. The checks are either-or: a scan passes when ANY enabled
-- check passes, so a school can switch on both and a phone on mobile data
-- inside the gate still works.
--
-- allowed_networks: the school's public internet addresses, comma-separated,
-- as single addresses or CIDR ranges ("103.21.4.7, 49.36.0.0/16"). A web page
-- cannot read the Wi-Fi name, so the address the request arrives from is
-- what is compared.
-- --------------------------------------------------------------------------
CREATE TABLE staff_checkin_settings (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id         BIGINT        NOT NULL,

    late_after        TIME          NOT NULL DEFAULT '09:15',

    require_location  BOOLEAN       NOT NULL DEFAULT FALSE,
    latitude          NUMERIC(9,6),
    longitude         NUMERIC(9,6),
    radius_meters     INTEGER       NOT NULL DEFAULT 200,

    require_network   BOOLEAN       NOT NULL DEFAULT FALSE,
    allowed_networks  VARCHAR(500),

    created_at        TIMESTAMPTZ   NOT NULL,
    created_by        VARCHAR(100),
    updated_at        TIMESTAMPTZ   NOT NULL,
    updated_by        VARCHAR(100),
    version           BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_staff_checkin_settings_school UNIQUE (school_id),
    CONSTRAINT fk_staff_checkin_settings_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,

    CONSTRAINT ck_checkin_radius CHECK (radius_meters BETWEEN 20 AND 5000),
    CONSTRAINT ck_checkin_latitude CHECK (latitude IS NULL OR latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_checkin_longitude CHECK (longitude IS NULL OR longitude BETWEEN -180 AND 180),
    -- A location check needs a location to check against.
    CONSTRAINT ck_checkin_location_set CHECK (
        NOT require_location OR (latitude IS NOT NULL AND longitude IS NOT NULL)
    ),
    CONSTRAINT ck_checkin_network_set CHECK (
        NOT require_network OR (allowed_networks IS NOT NULL AND allowed_networks <> '')
    )
);


-- --------------------------------------------------------------------------
-- Row-level security: the same four steps every tenant table gets.
-- --------------------------------------------------------------------------
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY['staff_attendance', 'staff_checkin_settings']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', tenant_table);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', tenant_table);

        EXECUTE format($policy$
            CREATE POLICY tenant_isolation ON %I
                USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
                WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
        $policy$, tenant_table);
    END LOOP;
END $$;


-- --------------------------------------------------------------------------
-- Permissions.
--
-- SCHOOL_ADMIN must be granted them here: V3 gave that role every permission
-- as a one-off INSERT, so later permissions are not inherited (see V14).
-- A school can give them to another role -- a gatekeeper, a vice-principal --
-- from its own roles.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('staff_attendance:read', 'staff_attendance', 'read', 'View staff attendance'),
    ('staff_attendance:mark', 'staff_attendance', 'mark', 'Mark staff attendance, by scanning ID cards or by hand')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN'
  AND p.code IN ('staff_attendance:read', 'staff_attendance:mark')
ON CONFLICT DO NOTHING;
