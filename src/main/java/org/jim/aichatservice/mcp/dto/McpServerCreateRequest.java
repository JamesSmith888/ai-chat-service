package org.jim.aichatservice.mcp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

import java.util.Map;

public record McpServerCreateRequest(
        @NotBlank @Size(min = 1, max = 100) String name,
        @NotBlank @URL @Size(max = 500) String url,
        Boolean requiresAuth,   // null → false (backward compatible)

        /**
         * Optional custom HTTP headers sent with every request to this server.
         * Typical use: {@code Authorization: Bearer <token>}, {@code X-API-Key: <key>}.
         * Values are encrypted at rest (AES-256-GCM); never returned in plaintext.
         *
         * Caller must transmit this over HTTPS only — not validated server-side
         * since HTTPS-enforcement is the transport layer's responsibility.
         */
        Map<String, String> headers  // null → no custom headers
) {}

