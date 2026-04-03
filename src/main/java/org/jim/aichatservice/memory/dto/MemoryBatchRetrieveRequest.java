package org.jim.aichatservice.memory.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Request body for the internal batch memory retrieval endpoint.
 *
 * <p>Combines the work of 5 separate HTTP calls into a single round-trip:
 * profile (list), notes (search), episodic (search), procedural (search),
 * and summary (get by thread_id).</p>
 *
 * <p>Called by the Python {@code retrieve_memories()} function at the start
 * of every conversation turn.</p>
 */
public record MemoryBatchRetrieveRequest(
        /** Keyword for notes/episodic search (last user message). */
        @Size(max = 500) String keyword,

        /** Optional embedding vector for semantic search (null → keyword fallback). */
        List<Double> queryEmbedding,

        /** Dimension of the embedding vector; required when queryEmbedding is provided. */
        Integer embeddingDims,

        /** Thread ID for summary lookup; null if not in a thread context. */
        @Size(max = 255) String threadId,

        /** Max notes to return. */
        @Min(1) @Max(50) int notesLimit,

        /** Max episodic memories to return. */
        @Min(1) @Max(50) int episodicLimit,

        /** Max procedural memories to return. */
        @Min(1) @Max(50) int proceduralLimit
) {}
