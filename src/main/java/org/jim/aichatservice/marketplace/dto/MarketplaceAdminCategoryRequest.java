package org.jim.aichatservice.marketplace.dto;

import jakarta.validation.constraints.*;

import java.util.UUID;

public record MarketplaceAdminCategoryRequest(
        UUID id,

        @NotBlank @Pattern(regexp = "MCP|SKILL", message = "itemType must be MCP or SKILL")
        String itemType,

        @NotBlank @Size(max = 50)
        String slug,

        @NotBlank @Size(max = 100)
        String displayName,

        @Size(max = 500)
        String description,

        @Size(max = 100)
        String icon,

        Integer sortOrder
) {}
