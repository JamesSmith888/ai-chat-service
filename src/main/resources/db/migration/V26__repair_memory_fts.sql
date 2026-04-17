-- V26: Repair / ensure FTS infrastructure for user_memories
--
-- V23 added the search_vector column, backfill, trigger, and GIN index.
-- If V23 was recorded in Flyway's schema_history but its DDL never persisted
-- (e.g. the Supavisor transaction-mode pooler rolled back the connection
-- mid-migration), the column will be absent even though Flyway believes the
-- migration is done.  This script re-applies all V23 DDL idempotently using
-- IF NOT EXISTS / CREATE OR REPLACE so it is safe to run even on a DB that
-- already has the full FTS setup from V23.

-- 1. Ensure the tsvector column exists.
ALTER TABLE user_memories
    ADD COLUMN IF NOT EXISTS search_vector tsvector;

-- 2. Backfill any rows that are still NULL (new rows or those missed by V23).
UPDATE user_memories
SET search_vector = to_tsvector('simple', value::text)
WHERE search_vector IS NULL;

-- 3. GIN index for @@ matching and ts_rank scoring.
CREATE INDEX IF NOT EXISTS idx_user_memories_search_vector
    ON user_memories USING GIN (search_vector);

-- 4. Compound index used by the FTS WHERE clause before the GIN scan.
CREATE INDEX IF NOT EXISTS idx_user_memories_user_type_fts
    ON user_memories (user_id, memory_type)
    WHERE search_vector IS NOT NULL;

-- 5. Trigger function (CREATE OR REPLACE is idempotent).
CREATE OR REPLACE FUNCTION trg_user_memories_search_vector()
RETURNS trigger AS $$
BEGIN
    NEW.search_vector := to_tsvector('simple', NEW.value::text);
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- 6. Trigger (DROP IF EXISTS + CREATE is the idempotent DDL pattern for triggers).
DROP TRIGGER IF EXISTS trig_user_memories_fts ON user_memories;
CREATE TRIGGER trig_user_memories_fts
    BEFORE INSERT OR UPDATE ON user_memories
    FOR EACH ROW EXECUTE FUNCTION trg_user_memories_search_vector();
