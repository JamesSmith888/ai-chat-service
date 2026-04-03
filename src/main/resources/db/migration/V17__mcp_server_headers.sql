-- V17: MCP server configs - encrypted HTTP headers support
--
-- Adds an encrypted BYTEA column to store per-server custom HTTP headers
-- (e.g. Authorization: Bearer <token>, X-API-Key: <key>).
-- The column is nullable: NULL means no custom headers (backward compatible).
-- Encryption: AES-256-GCM via the existing AesBytesEncryptor Bean,
-- same key as API_KEY_ENCRYPTION_SECRET.

ALTER TABLE mcp_server_configs
    ADD COLUMN IF NOT EXISTS headers_encrypted BYTEA DEFAULT NULL;
