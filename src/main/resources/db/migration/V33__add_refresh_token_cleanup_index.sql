-- Speed up the periodic RefreshTokenCleanupScheduler query:
-- DELETE FROM refresh_tokens WHERE expires_at < :threshold OR revoked = true
--
-- A B-tree on expires_at + a partial index on revoked=true lets Postgres
-- combine two fast index scans instead of a sequential full-table scan.
-- The partial index is tiny (only consumed tokens) and perfectly targets
-- the OR branch.
--
-- Plain CREATE INDEX (not CONCURRENTLY) is fine here: refresh_tokens is a
-- small table and the migration runs at startup before any traffic.

CREATE INDEX IF NOT EXISTS idx_refresh_tokens_expires_at
    ON refresh_tokens (expires_at);

CREATE INDEX IF NOT EXISTS idx_refresh_tokens_revoked
    ON refresh_tokens (id) WHERE revoked = true;
