package org.jim.aichatservice.marketplace.dto;

/** Optional filter for the featured endpoint. */
public record MarketplaceFeaturedRequest(
        /** "MCP" or "SKILL"; null returns featured items of both types. */
        String itemType
) {}
