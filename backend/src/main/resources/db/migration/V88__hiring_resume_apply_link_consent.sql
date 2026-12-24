-- ==========================================================================
-- V88 -- Staff hiring: resume upload, the public apply link, and DPDP consent
-- (owner, 2026-12-16).
--
-- hiring_candidates gets:
--   resume_*        an optional resume (PDF or Word, up to 5 MB). The file
--                   lives in the school's own storage folder; it is deleted
--                   with the candidate (by hand or under the 12-month rule).
--   source          OFFICE (typed in by the school) or APPLY_LINK (sent by
--                   the candidate through the school's apply link).
--   qualification, experience_years   optional, as the candidate gives them.
--   consent_*       DPDP Act, 2023: when and how the candidate agreed to the
--                   school's notice, and which notice. Required by the app
--                   for every new candidate; older ones have none recorded.
--
-- hiring_apply_links: one per school; the link's code, on or off, and the
-- posts open for applying. The school wall (tenant_isolation).
--
-- hiring_apply_link_index: which school a link belongs to, by the SHA-256 of
-- its code. Deliberately NOT behind the school wall, like pay_link_index
-- (V29): the public apply page has no signed-in school and must find one
-- from the link alone. It holds no names and no candidate data.
--
-- No new permission: hiring:manage covers the link's settings.
-- ==========================================================================

ALTER TABLE hiring_candidates ADD COLUMN resume_key        VARCHAR(300);
ALTER TABLE hiring_candidates ADD COLUMN resume_name       VARCHAR(200);
ALTER TABLE hiring_candidates ADD COLUMN resume_type       VARCHAR(100);
ALTER TABLE hiring_candidates ADD COLUMN resume_size       INTEGER;
ALTER TABLE hiring_candidates ADD COLUMN source            VARCHAR(12) NOT NULL DEFAULT 'OFFICE';
ALTER TABLE hiring_candidates ADD COLUMN qualification     VARCHAR(200);
ALTER TABLE hiring_candidates ADD COLUMN experience_years  SMALLINT;
ALTER TABLE hiring_candidates ADD COLUMN consent_at        TIMESTAMPTZ;
ALTER TABLE hiring_candidates ADD COLUMN consent_how       VARCHAR(12);
ALTER TABLE hiring_candidates ADD COLUMN consent_notice    VARCHAR(30);

ALTER TABLE hiring_candidates ADD CONSTRAINT ck_hiring_candidates_resume CHECK (
    (resume_key IS NULL AND resume_name IS NULL AND resume_type IS NULL AND resume_size IS NULL)
    OR (resume_key IS NOT NULL AND resume_name IS NOT NULL AND resume_type IS NOT NULL
        AND resume_size BETWEEN 1 AND 5242880)
);
ALTER TABLE hiring_candidates ADD CONSTRAINT ck_hiring_candidates_source CHECK (source IN ('OFFICE', 'APPLY_LINK'));
ALTER TABLE hiring_candidates ADD CONSTRAINT ck_hiring_candidates_experience CHECK (experience_years BETWEEN 0 AND 60);
ALTER TABLE hiring_candidates ADD CONSTRAINT ck_hiring_candidates_consent CHECK (
    (consent_at IS NULL AND consent_how IS NULL AND consent_notice IS NULL)
    OR (consent_at IS NOT NULL AND consent_notice IS NOT NULL
        AND consent_how IN ('APPLY_LINK', 'ON_PAPER', 'BY_EMAIL', 'IN_PERSON', 'BY_PHONE'))
);

CREATE INDEX idx_hiring_candidates_source ON hiring_candidates (school_id, source);
-- The same phone for the same post from the apply link within 30 days is one application.
CREATE INDEX idx_hiring_candidates_phone ON hiring_candidates (school_id, phone);

CREATE TABLE hiring_apply_links (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id     BIGINT        NOT NULL,

    code          VARCHAR(64)   NOT NULL,
    enabled       BOOLEAN       NOT NULL DEFAULT FALSE,
    -- One post a line, as candidates will pick them.
    open_posts    VARCHAR(2000) NOT NULL DEFAULT '',

    created_at    TIMESTAMPTZ   NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ   NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_hiring_apply_links_school UNIQUE (school_id),
    CONSTRAINT uq_hiring_apply_links_code UNIQUE (code),
    CONSTRAINT fk_hiring_apply_links_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_hiring_apply_links_code CHECK (code ~ '^[A-Za-z0-9_-]{32,64}$')
);

ALTER TABLE hiring_apply_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE hiring_apply_links FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON hiring_apply_links
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

CREATE TABLE hiring_apply_link_index (
    token_hash   CHAR(64)     PRIMARY KEY,
    school_id    BIGINT       NOT NULL UNIQUE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT fk_hiring_apply_link_index_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE
);
