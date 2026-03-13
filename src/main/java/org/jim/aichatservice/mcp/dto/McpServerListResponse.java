package org.jim.aichatservice.mcp.dto;

import java.util.List;

public record McpServerListResponse(
        List<McpServerResponse> servers
) {}
