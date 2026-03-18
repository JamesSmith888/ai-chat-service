package org.jim.aichatservice.mcp.dto;

import java.time.Instant;
import java.util.UUID;

public record McpServerResponse(
        UUID id,
        String name,
        String url,
        boolean enabled,
        boolean requiresAuth,
        Instant createdAt
) {}
