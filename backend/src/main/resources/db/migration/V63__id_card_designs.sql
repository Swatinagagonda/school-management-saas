-- ==========================================================================
-- V63 -- The ID card designer, step A (owner, 2026-11-30).
--
-- id_card_designs: a school's own card designs, one row each: student or
-- staff cards, a name, and the layout (card size, and what is on the front
-- and the back) as JSON. The ready-made designs live in the code and are
-- not stored; a school copies one to change it.
--
-- id_card_design_defaults: which design prints, one per school for student
-- cards and one for staff cards: a ready-made design's id or a saved
-- design's uuid. No row means "Classic", the card printed before.
--
-- No new permission: the school admin designs (school:configure).
-- ==========================================================================

CREATE TABLE id_card_designs (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid        UUID         NOT NULL,
    school_id   BIGINT       NOT NULL,
    kind        VARCHAR(10)  NOT NULL,
    name        VARCHAR(100) NOT NULL,
    layout      JSONB        NOT NULL,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_id_card_designs_uuid UNIQUE (uuid),
    CONSTRAINT fk_id_card_designs_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_id_card_designs_kind CHECK (kind IN ('STUDENT', 'STAFF'))
);

CREATE INDEX idx_id_card_designs_school_kind ON id_card_designs (school_id, kind);

CREATE TABLE id_card_design_defaults (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id   BIGINT       NOT NULL,
    kind        VARCHAR(10)  NOT NULL,
    design_ref  VARCHAR(60)  NOT NULL,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    version     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_id_card_design_defaults UNIQUE (school_id, kind),
    CONSTRAINT fk_id_card_design_defaults_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_id_card_design_defaults_kind CHECK (kind IN ('STUDENT', 'STAFF'))
);

ALTER TABLE id_card_designs ENABLE ROW LEVEL SECURITY;
ALTER TABLE id_card_designs FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON id_card_designs
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

ALTER TABLE id_card_design_defaults ENABLE ROW LEVEL SECURITY;
ALTER TABLE id_card_design_defaults FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON id_card_design_defaults
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
