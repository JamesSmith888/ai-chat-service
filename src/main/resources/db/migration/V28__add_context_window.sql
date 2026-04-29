-- V28: Add context_window column to user_api_configs
-- Stores the model's context window size (tokens) as reported by the provider's
-- model listing API.  Used by the Python agent to compute history window without
-- falling back to heuristic lookup tables.

ALTER TABLE user_api_configs ADD COLUMN IF NOT EXISTS context_window INTEGER DEFAULT NULL;
