-- V21: Add index on marketplace_installs(item_id) to speed up install-count
-- decrements and uninstall queries that filter by item.
--
-- The existing composite UNIQUE constraint on (user_id, item_id) only creates
-- an index leading with user_id, so queries filtering solely by item_id
-- (e.g. decrementInstallCount, recalculateRatingCounters lookups) perform
-- sequential scans on large tables.  Adding a dedicated BTR index on item_id
-- keeps uninstall / rating operations O(log n) regardless of table size.

CREATE INDEX IF NOT EXISTS idx_marketplace_installs_item_id
    ON marketplace_installs (item_id);
