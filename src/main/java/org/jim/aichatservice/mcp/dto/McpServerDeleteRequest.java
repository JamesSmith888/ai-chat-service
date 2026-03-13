package org.jim.aichatservice.mcp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record McpServerDeleteRequest(
        @NotNull UUID id
) {}
