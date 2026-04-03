-- V16: Agent Skills multi-file support + full frontmatter fields
--
-- 1. Add optional frontmatter columns to user_skills
--    (license, compatibility, metadata, allowed_tools per agentskills.io spec)
-- 2. Create user_skill_files table for Tier-3 bundled resources
--    (references/*.md, scripts/*.py, assets/*, etc.)

-- ── 1. Extend user_skills ────────────────────────────────────────────────────

ALTER TABLE user_skills
    ADD COLUMN IF NOT EXISTS license         VARCHAR(255)    DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS compatibility   VARCHAR(500)    DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS metadata        JSONB           DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS allowed_tools   TEXT            DEFAULT NULL;

-- ── 2. Create user_skill_files ───────────────────────────────────────────────
-- Each row stores one bundled file belonging to a skill.
-- filename is a relative path from the skill root, e.g. "references/api.md"
-- or "scripts/extract.py".  MAX 255 chars covers all realistic paths.
-- content is stored as TEXT (UTF-8).  Binary blobs (images) are not supported.

CREATE TABLE IF NOT EXISTS user_skill_files (
    id          UUID            NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    skill_id    UUID            NOT NULL
                    REFERENCES user_skills(id) ON DELETE CASCADE,
    filename    VARCHAR(255)    NOT NULL,
    content     TEXT            NOT NULL DEFAULT '',
    created_at  TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_skill_file UNIQUE (skill_id, filename)
);

CREATE INDEX IF NOT EXISTS idx_user_skill_files_skill_id
    ON user_skill_files (skill_id);
