-- ==========================================================================
-- V93 -- Drafts of ID card styles (owner, 2026-12-12: "after editing keep
-- draft option"). Written first as V80 on its own branch; renumbered V93 on
-- 2026-12-24 to follow the migrations merged before it (V81 to V92).
--
-- A card style may hold one draft: a name and options saved while editing,
-- kept apart from the style itself. Printing always uses the style's own
-- name and options; the draft is never printed. Saving or using the style
-- for printing replaces it with the draft's changes and clears the draft;
-- "Discard draft" clears it.
--
-- New columns are empty, so every existing style stays exactly as it is.
-- The table keeps its school wall (tenant_isolation, V75).
--
-- Each step adds only what is not there yet: a database that already ran the
-- old V80 (the developer and test databases) is left exactly as it is.
-- ==========================================================================

ALTER TABLE id_card_styles ADD COLUMN IF NOT EXISTS draft_name     VARCHAR(60);
ALTER TABLE id_card_styles ADD COLUMN IF NOT EXISTS draft_options  JSONB;
ALTER TABLE id_card_styles ADD COLUMN IF NOT EXISTS draft_saved_at TIMESTAMPTZ;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_id_card_styles_draft') THEN
        ALTER TABLE id_card_styles ADD CONSTRAINT ck_id_card_styles_draft CHECK (
            (draft_options IS NULL AND draft_name IS NULL AND draft_saved_at IS NULL)
            OR (draft_options IS NOT NULL AND jsonb_typeof(draft_options) = 'object'
                AND draft_name IS NOT NULL AND btrim(draft_name) <> '' AND draft_saved_at IS NOT NULL)
        );
    END IF;
END
$$;
