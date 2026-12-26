-- Who brought the money to the counter (owner, 2026-12-26): a guardian's name or another person's, typed or
-- picked at Fee collection and printed on the receipt. Optional; older payments have none.
ALTER TABLE payments ADD COLUMN IF NOT EXISTS received_from VARCHAR(120);
