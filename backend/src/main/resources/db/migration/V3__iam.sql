-- ==========================================================================
-- V3 -- Identity and access management.
--
--   permissions        the fine-grained capability catalogue (global)
--   roles              named bundles of permissions
--   role_permissions   which permissions a role grants
--   users              login accounts
--   user_roles         which roles a user holds
--   refresh_tokens     server-side, revocable, rotating
--
-- Authorisation is PERMISSION-based, not role-enum based. Endpoints require a
-- permission such as 'student:create'; roles merely bundle permissions. That
-- is what lets a school create a custom role later, and lets PARENT and
-- STUDENT be added in a later phase, without touching a line of Java.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- permissions  (global catalogue, not tenant-scoped)
-- --------------------------------------------------------------------------
CREATE TABLE permissions (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code        VARCHAR(60)  NOT NULL,
    resource    VARCHAR(30)  NOT NULL,
    action      VARCHAR(30)  NOT NULL,
    description VARCHAR(200) NOT NULL,

    CONSTRAINT uq_permissions_code UNIQUE (code)
);

COMMENT ON TABLE permissions IS 'Capability catalogue. Endpoints require these, never role names.';


-- --------------------------------------------------------------------------
-- roles
--
-- school_id NULL marks a SYSTEM role: a template that every school shares.
-- When a school later defines its own role it gets a row with its school_id,
-- so custom roles cannot collide with or overwrite system ones.
-- --------------------------------------------------------------------------
CREATE TABLE roles (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id   BIGINT,
    code        VARCHAR(40)  NOT NULL,
    name        VARCHAR(80)  NOT NULL,
    description VARCHAR(200),
    is_system   BOOLEAN      NOT NULL DEFAULT FALSE,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT fk_roles_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE
);

-- Two partial unique indexes rather than one constraint.
--
-- A plain UNIQUE (school_id, code) would NOT prevent duplicate system roles:
-- PostgreSQL treats each NULL as distinct, so ('NULL','TEACHER') could be
-- inserted any number of times. These two indexes close that hole.
CREATE UNIQUE INDEX uq_roles_system_code ON roles (code) WHERE school_id IS NULL;
CREATE UNIQUE INDEX uq_roles_school_code ON roles (school_id, code) WHERE school_id IS NOT NULL;
CREATE INDEX idx_roles_school ON roles (school_id);


-- --------------------------------------------------------------------------
-- role_permissions
-- --------------------------------------------------------------------------
CREATE TABLE role_permissions (
    role_id       BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,

    CONSTRAINT pk_role_permissions PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_role_permissions_role FOREIGN KEY (role_id)
        REFERENCES roles (id) ON DELETE CASCADE,
    CONSTRAINT fk_role_permissions_permission FOREIGN KEY (permission_id)
        REFERENCES permissions (id) ON DELETE CASCADE
);

CREATE INDEX idx_role_permissions_permission ON role_permissions (permission_id);


-- --------------------------------------------------------------------------
-- users
--
-- school_id is NULL only for SUPER_ADMIN, our own platform operators. Every
-- other user belongs to exactly one school, and that column becomes the
-- tenant discriminator enforced in Phase 4.
-- --------------------------------------------------------------------------
CREATE TABLE users (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid                  UUID         NOT NULL DEFAULT gen_random_uuid(),

    school_id             BIGINT,

    email                 VARCHAR(255) NOT NULL,

    -- BCrypt hash. NEVER a plaintext or reversibly-encrypted password, and
    -- never selected into a DTO. BCrypt is deliberately slow, which is what
    -- makes offline cracking expensive.
    password_hash         VARCHAR(100) NOT NULL,

    first_name            VARCHAR(80)  NOT NULL,
    last_name             VARCHAR(80)  NOT NULL,
    phone                 VARCHAR(30),

    status                VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    email_verified_at     TIMESTAMPTZ,
    last_login_at         TIMESTAMPTZ,

    -- Brute-force protection, kept on the row so it survives a restart.
    failed_login_attempts INTEGER      NOT NULL DEFAULT 0,
    locked_until          TIMESTAMPTZ,

    must_change_password  BOOLEAN      NOT NULL DEFAULT FALSE,

    created_at            TIMESTAMPTZ  NOT NULL,
    created_by            VARCHAR(100),
    updated_at            TIMESTAMPTZ  NOT NULL,
    updated_by            VARCHAR(100),
    version               BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_users_uuid UNIQUE (uuid),
    CONSTRAINT fk_users_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_users_status CHECK (
        status IN ('PENDING', 'ACTIVE', 'SUSPENDED', 'LOCKED')
    ),
    CONSTRAINT ck_users_failed_attempts CHECK (failed_login_attempts >= 0)
);

-- The same person may legitimately hold an account at two different schools,
-- so email is unique PER SCHOOL rather than globally. Emails are stored
-- lowercase, and the index is on LOWER(email) so "Sara@x.com" cannot be
-- registered alongside "sara@x.com".
CREATE UNIQUE INDEX uq_users_school_email
    ON users (school_id, LOWER(email)) WHERE school_id IS NOT NULL;

-- Platform operators have no school, and NULLs are distinct in a composite
-- unique index, so they need their own partial index.
CREATE UNIQUE INDEX uq_users_platform_email
    ON users (LOWER(email)) WHERE school_id IS NULL;

CREATE INDEX idx_users_school ON users (school_id);
CREATE INDEX idx_users_status ON users (status);


-- --------------------------------------------------------------------------
-- user_roles
--
-- campus_id is deliberately absent: the campuses table does not exist until
-- Phase 4. It is added there, alongside campus-scoped access.
-- --------------------------------------------------------------------------
CREATE TABLE user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,

    CONSTRAINT pk_user_roles PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id)
        REFERENCES roles (id) ON DELETE CASCADE
);

CREATE INDEX idx_user_roles_role ON user_roles (role_id);


-- --------------------------------------------------------------------------
-- refresh_tokens
--
-- A JWT cannot be revoked: once signed it is valid until it expires. That is
-- fine for a 15-minute access token and unacceptable for a 7-day session. So
-- the long-lived half is an opaque random token stored HERE, which means it
-- can be revoked server-side.
--
-- Only the SHA-256 hash is stored. If this table leaked, the rows could not
-- be replayed as tokens -- the same reasoning as password hashing.
--
-- replaced_by_id records rotation: each use issues a new token and revokes
-- the old one. Presenting an already-revoked token means it was stolen, so
-- the whole chain is revoked.
-- --------------------------------------------------------------------------
CREATE TABLE refresh_tokens (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id        BIGINT       NOT NULL,
    token_hash     VARCHAR(64)  NOT NULL,
    expires_at     TIMESTAMPTZ  NOT NULL,
    revoked_at     TIMESTAMPTZ,
    replaced_by_id BIGINT,
    ip_address     VARCHAR(45),
    user_agent     VARCHAR(255),
    created_at     TIMESTAMPTZ  NOT NULL,

    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_refresh_tokens_replaced_by FOREIGN KEY (replaced_by_id)
        REFERENCES refresh_tokens (id) ON DELETE SET NULL
);

CREATE INDEX idx_refresh_tokens_user    ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);


-- ==========================================================================
-- Seed: permission catalogue
--
-- Covers the modules built in later phases. Seeding them now means an
-- endpoint can declare its permission the moment it is written.
-- ==========================================================================
INSERT INTO permissions (code, resource, action, description) VALUES
    ('school:read',        'school',     'read',     'View school profile and settings'),
    ('school:configure',   'school',     'configure','Change school profile and settings'),
    ('user:read',          'user',       'read',     'View users'),
    ('user:manage',        'user',       'manage',   'Create, update and deactivate users'),
    ('role:manage',        'role',       'manage',   'Create and modify roles and permissions'),

    ('student:read',       'student',    'read',     'View students'),
    ('student:create',     'student',    'create',   'Admit students'),
    ('student:update',     'student',    'update',   'Edit students'),
    ('student:delete',     'student',    'delete',   'Delete students'),

    ('staff:read',         'staff',      'read',     'View staff'),
    ('staff:create',       'staff',      'create',   'Add staff'),
    ('staff:update',       'staff',      'update',   'Edit staff'),
    ('staff:delete',       'staff',      'delete',   'Delete staff'),

    ('academics:read',     'academics',  'read',     'View classes, sections and subjects'),
    ('academics:manage',   'academics',  'manage',   'Manage classes, sections and subjects'),

    ('attendance:read',    'attendance', 'read',     'View attendance'),
    ('attendance:mark',    'attendance', 'mark',     'Mark attendance'),

    ('fee:manage',         'fee',        'manage',   'Manage fee heads and structures'),
    ('fee:generate',       'fee',        'generate', 'Generate invoices'),
    ('fee:collect',        'fee',        'collect',  'Collect payments'),
    ('fee:waive',          'fee',        'waive',    'Grant concessions and discounts'),
    ('fee:reverse',        'fee',        'reverse',  'Reverse a payment'),
    ('invoice:read',       'invoice',    'read',     'View invoices'),
    ('invoice:void',       'invoice',    'void',     'Void an invoice'),
    ('expense:manage',     'expense',    'manage',   'Record expenses'),

    ('exam:manage',        'exam',       'manage',   'Create and schedule exams'),
    ('marks:enter',        'marks',      'enter',    'Enter marks'),
    ('marks:publish',      'marks',      'publish',  'Publish results'),
    ('result:read',        'result',     'read',     'View results'),

    ('timetable:read',     'timetable',  'read',     'View timetable'),
    ('timetable:manage',   'timetable',  'manage',   'Manage timetable'),

    ('notice:read',        'notice',     'read',     'View notices'),
    ('notice:manage',      'notice',     'manage',   'Create and publish notices'),

    ('report:academic',    'report',     'academic', 'Run academic reports'),
    ('report:financial',   'report',     'financial','Run financial reports'),

    ('dashboard:admin',    'dashboard',  'admin',    'View the administrator dashboard'),
    ('dashboard:teacher',  'dashboard',  'teacher',  'View the teacher dashboard'),
    ('dashboard:finance',  'dashboard',  'finance',  'View the finance dashboard'),

    ('platform:manage',    'platform',   'manage',   'Manage tenants across the platform')
ON CONFLICT (code) DO NOTHING;


-- ==========================================================================
-- Seed: system roles
--
-- PARENT and STUDENT are deliberately absent. They arrive with the portal
-- work, and because authorisation is permission-based, adding them then is
-- two INSERTs rather than a code change.
-- ==========================================================================
INSERT INTO roles (code, name, description, is_system, created_at, updated_at, created_by, updated_by) VALUES
    ('SUPER_ADMIN',  'Super Administrator', 'Platform operator. Manages tenants, not their data.', TRUE, NOW(), NOW(), 'system', 'system'),
    ('SCHOOL_ADMIN', 'School Administrator','Full control of one school.',                          TRUE, NOW(), NOW(), 'system', 'system'),
    ('TEACHER',      'Teacher',             'Attendance and marks for assigned classes.',           TRUE, NOW(), NOW(), 'system', 'system'),
    ('ACCOUNTANT',   'Accountant',          'Fees, payments and financial reporting.',              TRUE, NOW(), NOW(), 'system', 'system'),
    ('STAFF',        'Staff',               'Non-teaching staff. Minimal access by default.',       TRUE, NOW(), NOW(), 'system', 'system')
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- Grant permissions to system roles.
--
-- SUPER_ADMIN gets platform:manage ONLY -- deliberately NOT the school data
-- permissions. We manage tenants; we do not read their student records. The
-- reference product markets exactly this promise, and it is only worth
-- anything if the permission model actually enforces it.
-- --------------------------------------------------------------------------
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'SUPER_ADMIN'
  AND p.code IN ('platform:manage')
ON CONFLICT DO NOTHING;

-- SCHOOL_ADMIN: everything within their school, but no platform access.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN'
  AND p.code <> 'platform:manage'
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'TEACHER'
  AND p.code IN (
      'student:read', 'academics:read',
      'attendance:read', 'attendance:mark',
      'marks:enter', 'result:read',
      'timetable:read', 'notice:read',
      'report:academic', 'dashboard:teacher'
  )
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'ACCOUNTANT'
  AND p.code IN (
      'student:read', 'staff:read', 'academics:read',
      'fee:manage', 'fee:generate', 'fee:collect', 'fee:waive',
      'invoice:read', 'expense:manage',
      'report:financial', 'notice:read', 'dashboard:finance'
  )
ON CONFLICT DO NOTHING;

-- STAFF starts with read-only visibility. Anything more is granted
-- explicitly, because "minimal by default" is the safe direction to be wrong.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.school_id IS NULL AND r.code = 'STAFF'
  AND p.code IN ('student:read', 'academics:read', 'notice:read', 'timetable:read')
ON CONFLICT DO NOTHING;
