-- Add per-server authorization flag to MCP server configurations.
-- When requires_auth = TRUE, the AI agent will call request_authorization
-- before using any tool from that server, pausing the LangGraph workflow
-- until the user explicitly approves or denies the operation.
ALTER TABLE mcp_server_configs ADD COLUMN requires_auth BOOLEAN NOT NULL DEFAULT FALSE;
