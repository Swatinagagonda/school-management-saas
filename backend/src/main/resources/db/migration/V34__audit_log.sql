-- ==========================================================================
-- V34 -- The audit log (first use: staff sign-in role changes).
--
-- Designed in DATABASE_DESIGN.md section 4 long ago and built now, for the
-- first event that needs it. One row per security-relevant change: who did
-- it, to what, what it was before and after, and from where.
--
-- APPEND-ONLY. The application may insert and read, never change or remove:
-- a log the application could edit would prove nothing. V27's
-- mark_corrections is append-only the same way.
--
-- Other events -- sign-ins, payments, voids, publishing results -- are to be
-- written here by later steps, each with its own action name.
-- ==========================================================================

CREATE TABLE audit_log (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id    BIGINT        NOT NULL,
    -- Who did it. SET NULL keeps the record if the account is ever removed.
    user_id      BIGINT,
    action       VARCHAR(60)   NOT NULL,
    entity_type  VARCHAR(60)   NOT NULL,
    entity_id    VARCHAR(64)   NOT NULL,
    old_value    JSONB,
    new_value    JSONB,
    ip_address   INET,
    user_agent   VARCHAR(500),
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_audit_log_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_audit_log_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_audit_log_action CHECK (action ~ '^[A-Z][A-Z_]*$'),
    CONSTRAINT ck_audit_log_entity CHECK (entity_type <> '' AND entity_id <> '')
);

CREATE INDEX idx_audit_log_school_time ON audit_log (school_id, created_at DESC);
CREATE INDEX idx_audit_log_entity ON audit_log (entity_type, entity_id);


-- --------------------------------------------------------------------------
-- Row-level security, as on every tenant table.
-- --------------------------------------------------------------------------
ALTER TABLE audit_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit_log FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON audit_log
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

-- Append-only for the application (V5's default privileges granted it all four).
REVOKE UPDATE, DELETE ON audit_log FROM school_app;
