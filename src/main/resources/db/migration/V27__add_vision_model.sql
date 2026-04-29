-- V27: Add vision_model column to user_api_configs.
-- Allows users to specify a dedicated vision model per API config.
-- Same provider and API key are reused; only the model name differs.
-- NULL means "use the chat model for vision (if it supports it)" or
-- fall back to platform VISION_PROVIDER env vars.

ALTER TABLE user_api_configs
    ADD COLUMN IF NOT EXISTS vision_model VARCHAR(100) DEFAULT NULL;
