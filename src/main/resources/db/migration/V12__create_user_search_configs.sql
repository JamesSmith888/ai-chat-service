-- V12: User web search configurations
-- Each user may have at most one config per provider.
-- The "active" flag selects the config used by the AI agent for this user.

CREATE TABLE user_search_configs (
    id           UUID         NOT NULL DEFAULT gen_random_uuid(),
    user_id      BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider     VARCHAR(50)  NOT NULL,
    encrypted_api_key TEXT    NOT NULL,
    active       BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_user_search_configs PRIMARY KEY (id),
    CONSTRAINT uq_user_search_provider UNIQUE (user_id, provider)
);

CREATE INDEX idx_user_search_configs_user_id ON user_search_configs(user_id);
