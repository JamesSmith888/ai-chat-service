package org.jim.aichatservice.mcp.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

import java.util.Map;
import java.util.UUID;

/**
 * Request to update an existing MCP server configuration.
 * Only mutable fields may be changed: name, url, requiresAuth, headers.
 */
public record McpServerUpdateRequest(
        @NotNull
        UUID id,

        @Size(min = 1, max = 100)
        String name,

        @URL
        @Size(max = 500)
        String url,

        Boolean requiresAuth,

        /**
         * Replacement headers map.  When non-null, fully replaces existing headers.
         * Pass an empty map to remove all headers.
         * Pass null to leave existing headers unchanged.
         */
        Map<String, String> headers
) {}
