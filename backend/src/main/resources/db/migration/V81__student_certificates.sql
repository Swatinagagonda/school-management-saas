-- ==========================================================================
-- V81 -- Student certificates (owner, 2026-12-13, step C1).
--
-- Awards the office issues to students: 100% Attendance, Student of the
-- Class, Academic Excellence, Most Improved, Good Citizenship and a custom
-- award. Nothing is issued automatically: the office reviews a list and
-- confirms. Each certificate has a serial number of its own (CERT-2026-0001,
-- per school and calendar year), its date and who issued it, and can be
-- reprinted or cancelled with a reason; a cancelled one keeps its serial.
-- The student's name and class are kept as printed, so a reprint is the same
-- certificate. No QR code or barcode is ever printed on one.
--
-- Two new permissions, approved by the owner: certificate:read (the issue
-- history and reprints) and certificate:issue (issue and cancel). The
-- Principal role holds both. The School Admin role holds both too, but they
-- sit under a new switch, "Certificates", which is off for every admin until
-- the principal turns it on (Admin access). No other role gets them.
--
-- New tables only; nothing existing changes. The school wall
-- (tenant_isolation) on both, and the campus limit through the student, as on
-- student_optional_fees (V78).
-- ==========================================================================

INSERT INTO permissions (code, resource, action, description) VALUES
    ('certificate:read', 'certificate', 'read', 'See issued student certificates and reprint them'),
    ('certificate:issue', 'certificate', 'issue', 'Issue and cancel student certificates')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code IN ('PRINCIPAL', 'SCHOOL_ADMIN')
  AND p.code IN ('certificate:read', 'certificate:issue')
ON CONFLICT DO NOTHING;

-- The last serial number used, per school and calendar year.
CREATE TABLE certificate_counters (
    school_id    BIGINT   NOT NULL,
    year         SMALLINT NOT NULL,
    last_number  INTEGER  NOT NULL,

    CONSTRAINT pk_certificate_counters PRIMARY KEY (school_id, year),
    CONSTRAINT fk_certificate_counters_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_certificate_counters_number CHECK (last_number > 0)
);

ALTER TABLE certificate_counters ENABLE ROW LEVEL SECURITY;
ALTER TABLE certificate_counters FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON certificate_counters
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

CREATE TABLE student_certificates (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid           UUID          NOT NULL,
    school_id      BIGINT        NOT NULL,
    student_id     BIGINT        NOT NULL,
    kind           VARCHAR(30)   NOT NULL,
    title          VARCHAR(120)  NOT NULL,
    reason         VARCHAR(300),
    period_from    DATE,
    period_to      DATE,
    -- As printed: a reprint is the same certificate even if the record changes later.
    student_name   VARCHAR(200)  NOT NULL,
    class_name     VARCHAR(120),
    serial         VARCHAR(30)   NOT NULL,
    issued_on      DATE          NOT NULL,
    issued_by      VARCHAR(150)  NOT NULL,
    cancelled_on   DATE,
    cancelled_by   VARCHAR(150),
    cancel_reason  VARCHAR(300),

    created_at     TIMESTAMPTZ   NOT NULL,
    created_by     VARCHAR(100),
    updated_at     TIMESTAMPTZ   NOT NULL,
    updated_by     VARCHAR(100),
    version        BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_student_certificates_uuid UNIQUE (uuid),
    CONSTRAINT uq_student_certificates_serial UNIQUE (school_id, serial),
    CONSTRAINT fk_student_certificates_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_certificates_student FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE CASCADE,
    CONSTRAINT ck_student_certificates_kind CHECK (kind IN ('ATTENDANCE_100', 'STUDENT_OF_CLASS', 'ACADEMIC_EXCELLENCE',
                                                            'MOST_IMPROVED', 'GOOD_CITIZENSHIP', 'CUSTOM')),
    CONSTRAINT ck_student_certificates_title CHECK (btrim(title) <> ''),
    CONSTRAINT ck_student_certificates_period CHECK (period_from IS NULL OR period_to IS NULL OR period_to >= period_from),
    -- 100% Attendance always says for which period.
    CONSTRAINT ck_student_certificates_attendance CHECK (kind <> 'ATTENDANCE_100' OR (period_from IS NOT NULL AND period_to IS NOT NULL)),
    -- Cancelled: when, by whom and why, all three or none.
    CONSTRAINT ck_student_certificates_cancel CHECK (
        (cancelled_on IS NULL AND cancelled_by IS NULL AND cancel_reason IS NULL)
        OR (cancelled_on IS NOT NULL AND cancelled_by IS NOT NULL AND cancel_reason IS NOT NULL AND btrim(cancel_reason) <> ''))
);

CREATE INDEX idx_student_certificates_school ON student_certificates (school_id, issued_on DESC);
CREATE INDEX idx_student_certificates_student ON student_certificates (student_id);
-- The same award for the same student and period only once while it stands: two offices confirming at the same
-- moment cannot both issue it. A cancelled one no longer counts, so it can be issued again.
CREATE UNIQUE INDEX uq_student_certificates_award ON student_certificates
    (school_id, student_id, kind, lower(title), COALESCE(period_from, DATE '0001-01-01'), COALESCE(period_to, DATE '0001-01-01'))
    WHERE cancelled_on IS NULL;

ALTER TABLE student_certificates ENABLE ROW LEVEL SECURITY;
ALTER TABLE student_certificates FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON student_certificates
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

-- An admin of one campus sees and issues only their campus's students' certificates.
CREATE POLICY campus_limit ON student_certificates AS RESTRICTIVE
    USING      (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_certificates.student_id))
    WITH CHECK (current_campus() IS NULL OR EXISTS (SELECT 1 FROM students s WHERE s.id = student_certificates.student_id));
