package org.jim.aichatservice.memory.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * External representation of a single memory item.
 *
 * <p>The embedding field is intentionally omitted from responses to keep
 * payloads small; callers never need the raw vector back from the API.</p>
 */
public record MemoryResponse(
        UUID                id,
        String              memoryType,
        String              namespace,
        String              memKey,
        Map<String, Object> value,
        Instant             createdAt,
        Instant             updatedAt
) {}
