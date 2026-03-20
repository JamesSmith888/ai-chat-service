-- V10: Allow multiple API keys per provider
--
-- Previously each user could have at most one API key per provider
-- (UNIQUE(user_id, provider) constraint).  This migration removes that
-- constraint so users can configure several keys for the same provider
-- (e.g. separate work and personal DeepSeek keys) and choose which one
-- to use per conversation.
--
-- display_name is renamed to label — originally it was only required for
-- the 'custom' provider to name the gateway.  In the multi-key world it
-- becomes a general optional label for every provider (e.g. "工作账号",
-- "personal").  When blank the UI falls back to the masked key suffix.

ALTER TABLE user_api_configs
    DROP CONSTRAINT IF EXISTS user_api_configs_user_id_provider_key;

ALTER TABLE user_api_configs
    RENAME COLUMN display_name TO label;
