package org.jim.aichatservice.memory;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserMemoryRepository extends JpaRepository<UserMemory, UUID> {

    Optional<UserMemory> findByUserIdAndMemoryTypeAndNamespaceAndMemKey(
            Long userId, String memoryType, String namespace, String memKey);

    List<UserMemory> findAllByUserIdAndMemoryTypeOrderByUpdatedAtDesc(
            Long userId, String memoryType);

    void deleteByUserIdAndMemoryTypeAndNamespaceAndMemKey(
            Long userId, String memoryType, String namespace, String memKey);

    void deleteAllByUserId(Long userId);

    boolean existsByUserIdAndMemoryTypeAndNamespaceAndMemKey(
            Long userId, String memoryType, String namespace, String memKey);

    /**
     * Semantic search: return at most {@code limit} memories matching the given
     * {@code memoryType}, ranked by descending cosine similarity vs. the query embedding.
     *
     * <p>Only rows where {@code embedding IS NOT NULL} and dimensions match are considered.
     * Cosine similarity is computed inline via {@code unnest} to avoid dependency on a
     * custom PL/pgSQL function (which may land in a non-searchable schema on Supabase).</p>
     */
    @Query(value = """
            SELECT *
            FROM user_memories
            WHERE user_id        = :userId
              AND (:memoryType IS NULL OR memory_type = :memoryType)
              AND embedding      IS NOT NULL
              AND embedding_dims = :dims
            ORDER BY (
                SELECT SUM(a * b) / NULLIF(SQRT(SUM(a * a)) * SQRT(SUM(b * b)), 0)
                FROM unnest(embedding, CAST(:queryVec AS float8[])) AS t(a, b)
            ) DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<UserMemory> findBySemanticSimilarity(
            @Param("userId")      Long userId,
            @Param("memoryType")  String memoryType,  // null = all types
            @Param("queryVec")    String queryVec,    // passed as PG array literal: '{0.1,0.2,...}'
            @Param("dims")        int dims,
            @Param("limit")       int limit);

    /**
     * Keyword fallback: full-text search over the JSONB value, ranked by recency.
     * Used when no embedding is available for the query.
     */
    @Query(value = """
            SELECT *
            FROM user_memories
            WHERE user_id     = :userId
              AND (:memoryType IS NULL OR memory_type = :memoryType)
              AND value::text ILIKE '%' || :keyword || '%'
            ORDER BY updated_at DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<UserMemory> findByKeywordFallback(
            @Param("userId")     Long userId,
            @Param("memoryType") String memoryType,  // null = all types
            @Param("keyword")    String keyword,
            @Param("limit")      int limit);

    /**
     * Recency fallback: return the most recently updated memories of a given type.
     * Used when no query vector and no keyword are supplied.
     */
    @Query(value = """
            SELECT *
            FROM user_memories
            WHERE user_id     = :userId
              AND (:memoryType IS NULL OR memory_type = :memoryType)
            ORDER BY updated_at DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<UserMemory> findRecentByType(
            @Param("userId")     Long userId,
            @Param("memoryType") String memoryType,  // null = all types
            @Param("limit")      int limit);

    /** Count memories of a given type for a user (for capacity enforcement). */
    long countByUserIdAndMemoryType(Long userId, String memoryType);
}
