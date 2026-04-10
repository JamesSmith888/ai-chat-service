package org.jim.aichatservice.marketplace.dto;

import jakarta.validation.constraints.*;
import org.hibernate.validator.constraints.URL;

import java.util.UUID;

/**
 * Shared request body for admin create and update operations on marketplace items.
 * {@code id} must be null for create and non-null for update.
 */
public record MarketplaceAdminItemRequest(
        UUID id,

        @NotBlank @Pattern(regexp = "MCP|SKILL", message = "itemType must be MCP or SKILL")
        String itemType,

        @NotBlank @Size(max = 100)
        String name,

        @NotBlank @Size(max = 200)
        String displayName,

        @NotBlank @Size(max = 300)
        String shortDescription,

        @Size(max = 5_000, message = "description exceeds 5 000-character limit")
        String description,

        UUID categoryId,

        @Size(max = 100)
        String author,

        @Size(max = 100)
        String iconName,

        /** MCP only. */
        @URL @Size(max = 500)
        String serverUrl,

        /** MCP only. */
        Boolean requiresAuth,

        /** Skill only. Bounded to 100 000 chars (~25 000 tokens). */
        @Size(max = 100_000, message = "skillBody exceeds 100 000-character limit")
        String skillBody,

        /** Comma-separated tags, max 500 chars total. */
        @Size(max = 500)
        String tags,

        Boolean featured,

        @Pattern(regexp = "active|inactive|deprecated",
                 message = "status must be active, inactive, or deprecated")
        String status
) {}
