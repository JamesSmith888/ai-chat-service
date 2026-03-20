package org.jim.aichatservice.marketplace.dto;

import java.util.UUID;

public record MarketplaceCategoryResponse(
        UUID id,
        /** URL-safe slug, e.g. "search-web". */
        String slug,
        String displayName,
        String description,
        /** Material icon name, e.g. "search". */
        String icon,
        /** "MCP" or "SKILL" — required by Flutter to filter category chips by type. */
        String itemType
) {}
