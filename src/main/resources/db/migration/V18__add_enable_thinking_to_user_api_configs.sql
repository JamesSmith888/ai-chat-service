-- V18: add enable_thinking flag to user_api_configs
--
-- Stores whether the user has explicitly enabled extended thinking / chain-of-thought
-- for a given model configuration.  Defaults to FALSE — thinking is opt-in.
--
-- The Python agent reads this flag via the internal /active and /by-id endpoints
-- and injects provider-specific reasoning parameters (e.g. reasoning: {enabled: true}
-- for OpenRouter models, enable_thinking: true for DeepSeek R1) before each LLM call.

ALTER TABLE user_api_configs
    ADD COLUMN IF NOT EXISTS enable_thinking BOOLEAN NOT NULL DEFAULT FALSE;
