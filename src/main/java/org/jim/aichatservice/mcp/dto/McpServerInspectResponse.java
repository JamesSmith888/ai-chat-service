package org.jim.aichatservice.mcp.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

public record McpServerInspectResponse(
        List<McpToolInfo> tools,
        List<McpResourceInfo> resources,
        List<McpPromptInfo> prompts
) {
    public record McpToolInfo(
            String name,
            String description,
            @JsonProperty("input_schema") Map<String, Object> inputSchema
    ) {}

    public record McpResourceInfo(
            String uri,
            String name,
            String description,
            @JsonProperty("mime_type") String mimeType
    ) {}

    public record McpPromptInfo(
            String name,
            String description
    ) {}
}
