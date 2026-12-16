-- ==========================================================================
-- V87 -- Staff hiring: an interview question bank and question papers
-- (owner, 2026-12-16).
--
-- hiring_questions: the school's own interview questions, per post (the same
-- words as a candidate's "Applied for"): the question, its marks and an
-- optional answer key. Shared by the whole school, so the school wall
-- (tenant_isolation) only and no campus limit: a question is about the post,
-- never about a candidate. A question appears once per post: the same words,
-- ignoring capitals and extra spaces, are refused. At most 300 per post,
-- checked by the app.
--
-- hiring_rounds gets a plain-text copy of the questions printed for that
-- round, and when. It lives on the round, so it goes with the candidate
-- under the 12-month rule (rounds are deleted with their candidate).
--
-- No new permission: hiring:manage covers it. A new table and two new
-- nullable columns; nothing existing changes.
-- ==========================================================================

CREATE TABLE hiring_questions (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid          UUID          NOT NULL,

    school_id     BIGINT        NOT NULL,

    post          VARCHAR(100)  NOT NULL,
    question      VARCHAR(1000) NOT NULL,
    marks         NUMERIC(5, 2) NOT NULL,
    answer_key    VARCHAR(2000),

    created_at    TIMESTAMPTZ   NOT NULL,
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ   NOT NULL,
    updated_by    VARCHAR(100),
    version       BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_hiring_questions_uuid UNIQUE (uuid),
    CONSTRAINT fk_hiring_questions_school FOREIGN KEY (school_id) REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT ck_hiring_questions_text CHECK (btrim(post) <> '' AND btrim(question) <> ''),
    CONSTRAINT ck_hiring_questions_marks CHECK (marks > 0 AND marks <= 100)
);

-- The same question twice for one post, ignoring capitals and extra spaces.
CREATE UNIQUE INDEX uq_hiring_questions_post_question ON hiring_questions (
    school_id,
    lower(regexp_replace(btrim(post), '\s+', ' ', 'g')),
    lower(regexp_replace(btrim(question), '\s+', ' ', 'g'))
);

ALTER TABLE hiring_questions ENABLE ROW LEVEL SECURITY;
ALTER TABLE hiring_questions FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON hiring_questions
    USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
    WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT);

ALTER TABLE hiring_rounds ADD COLUMN paper_text TEXT;
ALTER TABLE hiring_rounds ADD COLUMN paper_printed_at TIMESTAMPTZ;
ALTER TABLE hiring_rounds ADD CONSTRAINT ck_hiring_rounds_paper
    CHECK ((paper_text IS NULL) = (paper_printed_at IS NULL) AND length(coalesce(paper_text, '')) <= 400000);
