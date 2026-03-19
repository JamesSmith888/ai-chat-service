package org.jim.aichatservice.marketplace.dto;

/** Optional filter for the categories endpoint. */
public record MarketplaceCategoriesRequest(
        /** "MCP" or "SKILL"; null returns all categories. */
        String itemType
) {}
