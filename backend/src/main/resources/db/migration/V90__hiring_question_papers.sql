-- ==========================================================================
-- V90 -- Staff hiring: uploaded question papers (owner, 2026-12-17).
--
-- A school uploads its own ready question papers for each post (the same
-- words as a candidate's "Applied for"): a title, and the file (PDF, Word
-- .docx, or a JPG/PNG photo of a paper, up to 10 MB). The file lives in the
-- school's own storage folder and goes when the paper is removed. At most
-- 50 papers a post, checked by the app.
--
-- Shared by the whole school, like the question bank (V87): the school wall
-- (tenant_isolation) only, no campus limit; a paper is about the post, never
-- a candidate. No new permission: hiring:manage covers it. A new table only.
-- ==========================================================================

CREATE TABLE hiring_question_papers (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid          UUID          NOT NULL,

    school_id     BIGINT        NOT NULL,

    post          VARCHAR(100)  NOT NULL,
    title         VARCHAR(120)  NOT NULL,
    file_key      VARCHAR(300)  NOT NULL,
    file_name     VARCHAR(200)  NOT NULL,
    file_type     VARCHAR(100)  NOT NULL,
    file_size     INTEGER       NOT NULL,

    created_at    TIMESTAMPTZ   NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ   NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_hiring_question_papers_uuid UNIQUE (uuid),
    CONSTRAINT fk_hiring_question_papers_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_hiring_question_papers_text CHECK (btrim(post) <> '' AND btrim(title) <> ''),
    CONSTRAINT ck_hiring_question_papers_size CHECK (file_size BETWEEN 1 AND 10485760),
    CONSTRAINT ck_hiring_question_papers_type CHECK (file_type IN (
        'application/pdf', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document', 'image/jpeg', 'image/png'))
);

CREATE INDEX idx_hiring_question_papers_post ON hiring_question_papers (school_id, lower(post));

ALTER TABLE hiring_question_papers ENABLE ROW LEVEL SECURITY;
ALTER TABLE hiring_question_papers FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON hiring_question_papers
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);
