-- ==========================================================================
-- V67 -- A photo on a sign-in account (owner, 2026-12-01).
--
-- For a school admin added under Admin access, who has no staff record to
-- hold a photo (like the video the owner sent: "Photo (optional)" when adding
-- an admin). The storage key, as on staff and students (photo_url); the file
-- itself is in the school's file storage. Shown in the Admin access table and,
-- when the person has no staff photo, in their own top bar.
-- ==========================================================================

ALTER TABLE users ADD COLUMN photo_url VARCHAR(500);
