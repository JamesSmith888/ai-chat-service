-- V5: User LLM API Key configurations
-- Stores per-user LLM provider API keys (AES-256-GCM encrypted) and model selection.
-- Each user may have at most one config per provider (UNIQUE constraint).
-- Only one config per user can be active at a time (enforced by service layer).

CREATE TABLE user_api_configs (
    id                UUID        NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id           BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider          VARCHAR(50) NOT NULL,     -- 'deepseek' | 'openai' | 'anthropic' | 'custom'
    encrypted_api_key TEXT        NOT NULL,     -- AesBytesEncryptor GCM output, Base64-encoded
    model             VARCHAR(100),             -- e.g. 'deepseek-chat', 'gpt-4o'
    base_url          VARCHAR(500),             -- only for 'custom' provider
    display_name      VARCHAR(100),             -- friendly label (required for 'custom')
    active            BOOLEAN     NOT NULL DEFAULT FALSE,
    needs_update      BOOLEAN     NOT NULL DEFAULT FALSE,  -- flagged by Python when key auth fails
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, provider)
);

CREATE INDEX idx_user_api_configs_user_id   ON user_api_configs(user_id);
CREATE INDEX idx_user_api_configs_user_active ON user_api_configs(user_id, active);
