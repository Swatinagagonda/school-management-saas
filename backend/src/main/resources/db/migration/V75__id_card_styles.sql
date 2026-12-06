-- ==========================================================================
-- V75 -- ID card styles (owner, 2026-12-03): a school's own saved copies of
-- a card look, made with "Copy and edit".
--
-- Options only: each row's options are choices from fixed lists (colours,
-- font, which details and in what order, photo shape and size, logo place,
-- corners, the back side), never free positions. The server checks every
-- option before saving. A school keeps at most 20 copies; the app says so.
--
-- Walled off per school like every other school table (V5): row-level
-- security with the tenant_isolation policy. The app's database role
-- (school_app) is given its rights by V5's default privileges.
--
-- V63's id_card_designs and id_card_design_defaults (the free editor) were
-- dropped by V64 and are not reused.
-- ==========================================================================

CREATE TABLE id_card_styles (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid        UUID         NOT NULL,
    school_id   BIGINT       NOT NULL,
    kind        VARCHAR(10)  NOT NULL,
    name        VARCHAR(60)  NOT NULL,
    options     JSONB        NOT NULL,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_id_card_styles_uuid UNIQUE (uuid),
    CONSTRAINT uq_id_card_styles_name UNIQUE (school_id, kind, name),
    CONSTRAINT fk_id_card_styles_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_id_card_styles_kind CHECK (kind IN ('STUDENT', 'STAFF')),
    CONSTRAINT ck_id_card_styles_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_id_card_styles_options CHECK (jsonb_typeof(options) = 'object')
);

CREATE INDEX idx_id_card_styles_school ON id_card_styles (school_id);

ALTER TABLE id_card_styles ENABLE ROW LEVEL SECURITY;
ALTER TABLE id_card_styles FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON id_card_styles
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
