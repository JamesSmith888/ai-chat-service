-- V29: User preferences key/value store.
--
-- Initial use case: per-user auto-approval mode for the Python agent's
-- approval cascade (constraint #86 in ai-chat-agent).  Schema is generic
-- so future small per-user knobs (e.g. theme, default model hint) can
-- piggy-back without another migration.
--
-- The table is intentionally NOT linked to user_api_configs / user_skills:
-- preferences are global to the user, not per-config or per-skill.

CREATE TABLE IF NOT EXISTS user_preferences
(
    user_id    BIGINT       NOT NULL,
    pref_key   VARCHAR(64)  NOT NULL,
    pref_value VARCHAR(256) NOT NULL,
    updated_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Composite PK so the same user can have multiple distinct keys,
    -- and (user_id, key) uniqueness is enforced atomically by the DB
    -- (used by the UPSERT path in UserPreferenceRepository).
    CONSTRAINT pk_user_preferences PRIMARY KEY (user_id, pref_key),

    -- ON DELETE CASCADE: when a user is removed, sweep their prefs.
    CONSTRAINT fk_user_preferences_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

-- Lookup-by-key index for the (rare) admin path that audits a single
-- preference across all users.  The PK already covers per-user lookup.
CREATE INDEX IF NOT EXISTS idx_user_preferences_key ON user_preferences (pref_key);

COMMENT ON TABLE user_preferences IS
    'Per-user key/value preference store. Values are short, non-sensitive strings.';
COMMENT ON COLUMN user_preferences.pref_key IS
    'Stable identifier, e.g. ''approval_mode''. Lowercase snake_case.';
COMMENT ON COLUMN user_preferences.pref_value IS
    'String form of the preference value. Validation is service-layer.';
