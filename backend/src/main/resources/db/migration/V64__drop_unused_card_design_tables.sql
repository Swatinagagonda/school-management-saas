-- ==========================================================================
-- V64 -- The two tables V63 added for saved card designs are not used
-- (owner, 2026-11-30): the free designer was dropped for one simple Design
-- page, whose choices are kept in the school's saved ID card design (the
-- schools.id_card_design JSON, V40). Nothing reads or writes these tables.
--
-- The defaults table first: neither refers to the other, but it goes in the
-- reverse order V63 made them. Their row-level security policies go with them.
-- ==========================================================================

DROP TABLE IF EXISTS id_card_design_defaults;
DROP TABLE IF EXISTS id_card_designs;
