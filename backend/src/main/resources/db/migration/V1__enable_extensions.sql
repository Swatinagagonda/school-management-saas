-- ==========================================================================
-- V1 -- PostgreSQL extensions required by the schema that follows.
--
-- Kept as its own migration because extensions are a database-level concern,
-- they must exist before any object that depends on them, and in a managed
-- environment they may need elevated privileges that later migrations do not.
-- ==========================================================================

-- Trigram indexing, used for student and staff name search.
--
-- Why this matters: a plain  LIKE '%ayesha%'  cannot use a B-tree index at
-- all, so it degrades into a full table scan. A GIN index over trigrams makes
-- that same search index-backed. See docs/DATABASE_DESIGN.md, "Performance".
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Note: gen_random_uuid() is built into PostgreSQL 13+, so pgcrypto is not
-- required for the uuid columns described in the database design.
