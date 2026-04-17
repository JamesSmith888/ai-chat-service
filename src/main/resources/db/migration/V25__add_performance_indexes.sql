-- V25: Performance indexes and anonymous quota TTL column
--
-- 1. Compound index on user_memories (user_id, memory_type) — non-partial so it covers
--    the ILIKE keyword fallback (Tier 3 in searchByStrategy), which filters on these
--    two columns without the search_vector IS NOT NULL condition required by V23's
--    idx_user_memories_user_type_fts partial index.
--
-- 2. Composite index on marketplace_items (featured, item_type, status) for the
--    "get featured items by type" query used on the marketplace home screen.
--    The existing idx_marketplace_items_featured only covers `featured` alone,
--    causing index scan + re-filter for the common item_type=? AND status='ACTIVE' predicate.
--
-- 3. Index on anonymous_quotas (created_at) to support efficient TTL cleanup of
--    old rows (delete entries older than 90 days).  Without an index on created_at,
--    the cleanup query degrades to a full table scan.

-- 1. Non-partial user_memories index for ILIKE fallback queries
CREATE INDEX IF NOT EXISTS idx_user_memories_user_type
    ON user_memories (user_id, memory_type);

-- 2. Marketplace featured + item_type + status composite index
CREATE INDEX IF NOT EXISTS idx_marketplace_items_featured_type_status
    ON marketplace_items (featured, item_type, status)
    WHERE status = 'ACTIVE';

-- 3. Anonymous quota TTL cleanup index
CREATE INDEX IF NOT EXISTS idx_anonymous_quotas_created_at
    ON anonymous_quotas (created_at);
