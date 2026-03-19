package org.jim.aichatservice.memory.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * Request body for the internal PUT/upsert memory endpoint.
 *
 * <p>Called by the Python agent to store or update a single memory entry.</p>
 */
public record MemoryPutRequest(
        @NotBlank @Size(max = 50)  String memoryType,
        @NotBlank @Size(max = 255) String namespace,
        @NotBlank @Size(max = 255) String memKey,
        Map<String, Object>         value,       // required — the content to store
        List<Double>                embedding,   // nullable — pre-computed float vector
        Integer                     embeddingDims
) {}
