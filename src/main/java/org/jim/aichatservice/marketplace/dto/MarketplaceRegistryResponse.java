package org.jim.aichatservice.marketplace.dto;

import java.util.UUID;

public record MarketplaceRegistryResponse(
        UUID id,
        String name,
        String description,
        String url,
        String iconUrl,
        /** "MCP", "SKILL", or "BOTH". */
        String registryType
) {}
