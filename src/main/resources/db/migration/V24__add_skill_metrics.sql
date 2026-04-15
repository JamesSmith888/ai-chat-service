-- V24: Skill usage metrics
--
-- Adds activation_count and last_activated_at columns to user_skills
-- so the Python agent can track which skills are actually used and how
-- recently. This enables future features like:
--   - Surfacing "most used" skills in the catalog
--   - Pruning stale skills in consolidation
--   - Informing background skill review frequency

ALTER TABLE user_skills
    ADD COLUMN IF NOT EXISTS activation_count  INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS last_activated_at TIMESTAMPTZ;

-- Index to efficiently query active (recently used) skills per user
CREATE INDEX IF NOT EXISTS idx_user_skills_user_last_activated
    ON user_skills (user_id, last_activated_at DESC NULLS LAST)
    WHERE last_activated_at IS NOT NULL;
