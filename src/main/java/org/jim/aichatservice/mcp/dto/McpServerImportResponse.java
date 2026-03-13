package org.jim.aichatservice.mcp.dto;

import java.util.List;

public record McpServerImportResponse(
        int imported,
        int skipped,
        List<String> skippedNames
) {}
