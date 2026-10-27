-- ==========================================================================
-- V35 -- Leave requests and their approval.
--
--   1. leave_requests: one table for both kinds. A member of staff asks and
--      the principal decides (Step A); a parent asks for a child and the
--      class teacher decides (Step B). Exactly one of staff_id / student_id
--      is set, matching kind.
--
--   2. staff_attendance.source gains LEAVE: the days an approved request
--      marked "Leave", so they can be told apart from a day marked by hand
--      and taken back if the leave is cancelled before it happens.
--
--   3. notifications.type gains LEAVE: a request arrived, or was decided.
--
--   4. Two permissions:
--        leave:request  every staff role, to ask for their own leave
--        leave:approve  PRINCIPAL and SCHOOL_ADMIN, to decide on staff leave
-- ==========================================================================


-- --------------------------------------------------------------------------
-- leave_requests
--
-- days: the working days asked for, worked out when asked (weekly offs and
-- holidays skipped; a half day is 0.5), so the list and the card never have
-- to recount.
-- reason: shown only to the person deciding, never on the dashboard card.
-- decision_note: why it was rejected.
-- cut_short_on: approved leave cancelled once under way ends on this day;
-- the days after it are no longer leave.
-- --------------------------------------------------------------------------
CREATE TABLE leave_requests (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID          NOT NULL,
    school_id       BIGINT        NOT NULL,
    kind            VARCHAR(10)   NOT NULL,
    staff_id        BIGINT,
    student_id      BIGINT,
    -- Step B: the section the child was in when asked, which names the class teacher.
    section_id      BIGINT,

    leave_type      VARCHAR(10)   NOT NULL,
    from_date       DATE          NOT NULL,
    to_date         DATE          NOT NULL,
    half_day        BOOLEAN       NOT NULL DEFAULT FALSE,
    days            NUMERIC(5,1)  NOT NULL,
    reason          VARCHAR(500)  NOT NULL,
    status          VARCHAR(10)   NOT NULL DEFAULT 'REQUESTED',

    requested_by    BIGINT,
    decided_by      BIGINT,
    decided_at      TIMESTAMPTZ,
    decision_note   VARCHAR(255),
    cut_short_on    DATE,

    created_at      TIMESTAMPTZ   NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ   NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_leave_requests_uuid UNIQUE (uuid),

    CONSTRAINT fk_leave_requests_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_leave_requests_staff FOREIGN KEY (staff_id)
        REFERENCES staff (id) ON DELETE RESTRICT,
    CONSTRAINT fk_leave_requests_student FOREIGN KEY (student_id)
        REFERENCES students (id) ON DELETE RESTRICT,
    CONSTRAINT fk_leave_requests_section FOREIGN KEY (section_id)
        REFERENCES sections (id) ON DELETE SET NULL,
    CONSTRAINT fk_leave_requests_requester FOREIGN KEY (requested_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_leave_requests_decider FOREIGN KEY (decided_by)
        REFERENCES users (id) ON DELETE SET NULL,

    CONSTRAINT ck_leave_requests_kind CHECK (
        (kind = 'STAFF' AND staff_id IS NOT NULL AND student_id IS NULL)
        OR (kind = 'STUDENT' AND student_id IS NOT NULL AND staff_id IS NULL)
    ),
    CONSTRAINT ck_leave_requests_type CHECK (
        leave_type IN ('SICK', 'CASUAL', 'PERSONAL', 'FAMILY', 'OTHER')
    ),
    CONSTRAINT ck_leave_requests_status CHECK (
        status IN ('REQUESTED', 'APPROVED', 'REJECTED', 'CANCELLED')
    ),
    CONSTRAINT ck_leave_requests_dates CHECK (from_date <= to_date),
    CONSTRAINT ck_leave_requests_half_day CHECK (NOT half_day OR from_date = to_date),
    CONSTRAINT ck_leave_requests_days CHECK (days > 0),
    CONSTRAINT ck_leave_requests_reason CHECK (reason <> ''),
    CONSTRAINT ck_leave_requests_rejected CHECK (
        status <> 'REJECTED' OR (decision_note IS NOT NULL AND decision_note <> '')
    ),
    CONSTRAINT ck_leave_requests_cut_short CHECK (
        cut_short_on IS NULL OR (status = 'APPROVED' AND cut_short_on BETWEEN from_date AND to_date)
    )
);

CREATE INDEX idx_leave_requests_status ON leave_requests (school_id, kind, status);
CREATE INDEX idx_leave_requests_staff ON leave_requests (staff_id, from_date) WHERE staff_id IS NOT NULL;
CREATE INDEX idx_leave_requests_student ON leave_requests (student_id, from_date) WHERE student_id IS NOT NULL;

ALTER TABLE leave_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE leave_requests FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON leave_requests
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);


-- --------------------------------------------------------------------------
-- Days marked "Leave" by an approved request.
-- --------------------------------------------------------------------------
ALTER TABLE staff_attendance DROP CONSTRAINT ck_staff_attendance_source;
ALTER TABLE staff_attendance ADD CONSTRAINT ck_staff_attendance_source
    CHECK (source IN ('QR', 'MANUAL', 'LEAVE'));


-- --------------------------------------------------------------------------
-- LEAVE notifications.
-- --------------------------------------------------------------------------
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type CHECK (
    type IN ('NOTICE', 'ATTENDANCE_ABSENCE', 'INVOICE_GENERATED',
             'RESULT_PUBLISHED', 'RESULT_CORRECTED', 'LEAVE', 'ANNOUNCEMENT', 'SYSTEM')
);


-- --------------------------------------------------------------------------
-- Permissions.
--
-- leave:request goes to every staff role: anyone who works here may ask.
-- It is still their own leave only; the service ties it to the staff record
-- linked to the login.
--
-- leave:approve goes to PRINCIPAL, whose job it is, and to SCHOOL_ADMIN, who
-- decides when the school has no principal or the principal is the one
-- asking. Nobody decides on their own leave.
-- --------------------------------------------------------------------------
INSERT INTO permissions (code, resource, action, description) VALUES
    ('leave:request', 'leave', 'request', 'Ask for your own leave'),
    ('leave:approve', 'leave', 'approve', 'Approve or reject staff leave')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL
  AND r.code IN ('SCHOOL_ADMIN', 'PRINCIPAL', 'TEACHER', 'ACCOUNTANT', 'OFFICE_CLERK', 'STAFF')
  AND p.code = 'leave:request'
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code IN ('SCHOOL_ADMIN', 'PRINCIPAL') AND p.code = 'leave:approve'
ON CONFLICT DO NOTHING;
