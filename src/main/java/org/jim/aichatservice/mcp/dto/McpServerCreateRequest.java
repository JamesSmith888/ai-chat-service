package org.jim.aichatservice.mcp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

public record McpServerCreateRequest(
        @NotBlank @Size(min = 1, max = 100) String name,
        @NotBlank @URL @Size(max = 500) String url
) {}
