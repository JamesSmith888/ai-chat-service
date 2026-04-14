package org.jim.aichatservice.marketplace.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.UUID;

/**
 * Request body for the paginated marketplace list endpoint.
 * All filter fields are optional; absent values mean "no filter".
 */
public record MarketplaceListRequest(
        /** "MCP" or "SKILL"; null means both types. */
        String itemType,

        UUID categoryId,

        /** Free-text search against name, description, author, and tags. */
        String keyword,

        /**
         * Sort order: "popular" (default, by install count),
         * "newest" (by created date), or "rating" (by rating sum).
         */
        String sortBy,

        @Min(0) @Max(10000)
        int page,

        @Min(1) @Max(50)
        int size
) {
    public MarketplaceListRequest {
        if (sortBy == null || sortBy.isBlank()) sortBy = "popular";
        if (size <= 0) size = 20;
    }
}
