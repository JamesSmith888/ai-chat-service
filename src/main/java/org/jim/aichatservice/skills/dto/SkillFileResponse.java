package org.jim.aichatservice.skills.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Metadata of a single bundled skill file returned to the Flutter client.
 * Content is NOT included — fetch it separately via {@code /skills/file/content}
 * for Tier-3 lazy loading.
 */
public record SkillFileResponse(
        UUID id,
        String filename,
        Instant createdAt,
        Instant updatedAt
) {}
