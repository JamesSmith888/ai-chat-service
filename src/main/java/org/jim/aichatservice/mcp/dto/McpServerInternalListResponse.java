package org.jim.aichatservice.mcp.dto;

import java.util.List;
import java.util.Map;

public record McpServerInternalListResponse(
        List<McpServerInternalItem> servers
) {
    /**
     * Minimal MCP server payload for the Python agent's internal endpoint.
     * Headers are returned in plaintext (decrypted) since this endpoint is
     * protected by the internal JWT and only reachable from the Python service.
     */
    public record McpServerInternalItem(
            String id,
            String name,
            String url,
            boolean requiresAuth,
            Map<String, String> headers  // decrypted plaintext; empty map when none configured
    ) {}
}

