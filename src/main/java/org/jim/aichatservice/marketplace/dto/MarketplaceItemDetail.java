package org.jim.aichatservice.marketplace.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Full item representation used in the detail page.
 * Includes user-specific state when the caller is authenticated.
 */
public record MarketplaceItemDetail(
        UUID id,
        String itemType,
        String name,
        String displayName,
        String shortDescription,
        // Full Markdown description
        String description,
        String author,
        String iconName,
        // MCP-specific (null for SKILL items)
        String serverUrl,
        boolean requiresAuth,
        // Skill-specific (null for MCP items)
        String skillBody,
        long installCount,
        double averageRating,
        long ratingCount,
        boolean featured,
        List<String> tags,
        String categoryDisplayName,
        Instant createdAt,
        // User-specific state (null if the caller is anonymous)
        Integer userRating,
        boolean installed,
        boolean isBuiltin
) {}
