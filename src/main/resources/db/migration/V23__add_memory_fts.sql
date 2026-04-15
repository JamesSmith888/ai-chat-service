-- V23: Full-text search index for user_memories
--
-- Adds a tsvector column (maintained by trigger) on user_memories so that
-- keyword search can use an inverted GIN index with ts_rank() scoring instead
-- of the previous ILIKE '%keyword%' approach (full-table scan, no ranking).
--
-- Design notes:
-- * The 'simple' text-search configuration tokenises by whitespace and
--   lowercases each token. That covers English and Han-script text (every CJK
--   character is its own token) without needing external extensions like
--   zhparser. It is a deliberate trade-off: perfect for prefix / word-level
--   matching; less useful for multi-character CJK word boundaries.
-- * The column is populated by a BEFORE INSERT/UPDATE trigger so it stays in
--   sync automatically whenever a memory row is written.  Existing rows are
--   backfilled by the UPDATE at the bottom of this migration.
-- * The GIN index accelerates @@ and @> operators on tsvector columns.
-- * We keep the old ILIKE-based query in MemoryService.searchByStrategy() as
--   a safety fallback (returns results when tsquery produces NULL or empty).

-- 1. Add the generated-text column (nullable initially for the backfill).
ALTER TABLE user_memories
    ADD COLUMN IF NOT EXISTS search_vector tsvector;

-- 2. Backfill all existing rows.
UPDATE user_memories
SET search_vector = to_tsvector('simple', value::text)
WHERE search_vector IS NULL;

-- 3. GIN index for full-text queries (fast @@ matching + ranking).
CREATE INDEX IF NOT EXISTS idx_user_memories_search_vector
    ON user_memories USING GIN (search_vector);

-- 4. Compound index used by the FTS query's WHERE clause filtration
--    (user_id + memory_type) before GIN scan.
CREATE INDEX IF NOT EXISTS idx_user_memories_user_type_fts
    ON user_memories (user_id, memory_type)
    WHERE search_vector IS NOT NULL;

-- 5. Trigger function: keeps search_vector in sync on every write.
CREATE OR REPLACE FUNCTION trg_user_memories_search_vector()
RETURNS trigger AS $$
BEGIN
    NEW.search_vector := to_tsvector('simple', NEW.value::text);
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- 6. Attach the trigger (idempotent: drop first if it already exists).
DROP TRIGGER IF EXISTS trig_user_memories_fts ON user_memories;
CREATE TRIGGER trig_user_memories_fts
    BEFORE INSERT OR UPDATE OF value
    ON user_memories
    FOR EACH ROW
EXECUTE FUNCTION trg_user_memories_search_vector();
