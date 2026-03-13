package org.jim.aichatservice.mcp.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record McpServerInspectRequest(
        @NotNull UUID id
) {}
