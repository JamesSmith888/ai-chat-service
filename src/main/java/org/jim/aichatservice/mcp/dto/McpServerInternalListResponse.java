package org.jim.aichatservice.mcp.dto;

import java.util.List;

public record McpServerInternalListResponse(
        List<McpServerInternalItem> servers
) {
    public record McpServerInternalItem(
            String id,
            String name,
            String url,
            boolean requiresAuth
    ) {}
}
