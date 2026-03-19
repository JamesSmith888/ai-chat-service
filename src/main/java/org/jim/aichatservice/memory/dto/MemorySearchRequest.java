package org.jim.aichatservice.memory.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Request body for the internal semantic/keyword/recency search endpoint.
 *
 * <p>Search strategy is determined by Python:
 * <ul>
 *   <li>Provide {@code queryEmbedding} → vector cosine similarity search.</li>
 *   <li>Provide {@code keyword} (no embedding) → JSONB ILIKE keyword search.</li>
 *   <li>Neither provided → recency-ordered retrieval.</li>
 * </ul>
 * </p>
 */
public record MemorySearchRequest(
        @Size(max = 50) String    memoryType,      // nullable — null means search all types
        List<Double>              queryEmbedding,  // nullable
        Integer                   embeddingDims,   // nullable — required with queryEmbedding
        String                    keyword,         // nullable
        @Min(1) @Max(50) int      limit
) {}
