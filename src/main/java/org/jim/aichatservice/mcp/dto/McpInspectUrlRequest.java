package org.jim.aichatservice.mcp.dto;

import java.util.Map;

/**
 * Request from Java to the Python agent to introspect an MCP server.
 * {@code headers} carries decrypted custom headers so the Python service
 * can authenticate to the remote server during the inspect call.
 */
public record McpInspectUrlRequest(
        String url,
        Map<String, String> headers  // decrypted; null → no custom headers
) {}

