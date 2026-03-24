package org.jim.aichatservice.marketplace.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Compact item representation used in list/card views.
 */
public record MarketplaceItemSummary(
        UUID id,
        String itemType,
        String name,
        String displayName,
        String shortDescription,
        String author,
        String iconName,
        long installCount,
        double averageRating,
        long ratingCount,
        boolean featured,
        List<String> tags,
        String categoryDisplayName,
        Instant createdAt,
        boolean isBuiltin
) {}
