package org.jim.aichatservice.mcp.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record McpServerImportRequest(
        @NotNull @Valid List<McpServerCreateRequest> servers
) {}
