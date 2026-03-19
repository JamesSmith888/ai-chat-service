package org.jim.aichatservice.marketplace.dto;

import jakarta.validation.constraints.*;
import org.hibernate.validator.constraints.URL;

import java.util.UUID;

public record MarketplaceAdminRegistryRequest(
        UUID id,

        @NotBlank @Size(max = 100)
        String name,

        @Size(max = 500)
        String description,

        @NotBlank @URL @Size(max = 500)
        String url,

        @URL @Size(max = 500)
        String iconUrl,

        @NotBlank @Pattern(regexp = "MCP|SKILL|BOTH",
                           message = "registryType must be MCP, SKILL, or BOTH")
        String registryType,

        Integer sortOrder
) {}
