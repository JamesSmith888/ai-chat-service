package org.jim.aichatservice.memory.dto;

import java.util.List;

/**
 * Response body for the internal batch memory retrieval endpoint.
 *
 * <p>Returns all five memory groups in a single payload so the Python agent
 * needs only one HTTP round-trip instead of five.</p>
 */
public record MemoryBatchRetrieveResponse(
        List<MemoryResponse> profile,
        List<MemoryResponse> notes,
        List<MemoryResponse> episodic,
        List<MemoryResponse> procedural,
        MemoryResponse       summary   // nullable — null if no summary exists
) {}
