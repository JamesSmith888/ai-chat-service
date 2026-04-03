package org.jim.aichatservice.mcp.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record McpServerResponse(
        UUID id,
        String name,
        String url,
        boolean enabled,
        boolean requiresAuth,
        Instant createdAt,
        /**
         * Header keys with masked values (first-2 + *** + last-2 chars).
         * Null when no headers are configured.
         * Full values are never exposed via the public API.
         */
        Map<String, String> headersMasked
) {}

