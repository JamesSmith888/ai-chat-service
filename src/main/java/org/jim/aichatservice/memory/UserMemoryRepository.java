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
     * Full-text keyword search using the {@code search_vector} tsvector column
     * (added by migration V23) with {@code ts_rank()} relevance scoring.
     *
     * <p>Uses {@code plainto_tsquery('simple', :keyword)} which tokenises the
     * phrase by whitespace and ANDs the resulting terms — compatible with both
     * English and CJK text under the {@code simple} configuration.  Results are
     * ranked by relevance (highest first) then recency as a tie-breaker.</p>
     *
     * <p>Returns an empty list when {@code search_vector} is {@code NULL} for all
     * matching rows (e.g. before the V23 backfill completes).  In that case the
     * caller should fall through to {@link #findByKeywordFallback}.</p>
     */
    @Query(value = """
            SELECT *
            FROM user_memories
            WHERE user_id      = :userId
              AND (:memoryType IS NULL OR memory_type = :memoryType)
              AND search_vector IS NOT NULL
              AND search_vector @@ plainto_tsquery('simple', :keyword)
            ORDER BY ts_rank(search_vector, plainto_tsquery('simple', :keyword)) DESC,
                     updated_at DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<UserMemory> findByFts(
            @Param("userId")     Long userId,
            @Param("memoryType") String memoryType,  // null = all types
            @Param("keyword")    String keyword,
            @Param("limit")      int limit);

    /**
     * Keyword fallback: full-text search over the JSONB value, ranked by recency.
     * Used when FTS index is unavailable or when the tsquery produces no results.
     *
     * <p>The keyword is matched with a leading-and-trailing wildcard.  Special
     * PostgreSQL ILIKE pattern characters ({@code %}, {@code _}, {@code \}) inside
     * the keyword are escaped before binding so that user-supplied text is matched
     * literally rather than treated as a wildcard pattern.</p>
     */
    @Query(value = """
            SELECT *
            FROM user_memories
            WHERE user_id     = :userId
              AND (:memoryType IS NULL OR memory_type = :memoryType)
              AND value::text ILIKE '%' || :keyword || '%' ESCAPE '\\'
            ORDER BY updated_at DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<UserMemory> findByKeywordFallback(
            @Param("userId")     Long userId,
            @Param("memoryType") String memoryType,  // null = all types
            @Param("keyword")    String keyword,      // must be pre-escaped by caller
            @Param("limit")      int limit);

    /**
     * Fetch the single oldest memory entry of a given type for a user.
     * Used by enforceCapacity to evict in O(1) instead of loading all rows.
     */
    @Query(value = """
            SELECT *
            FROM user_memories
            WHERE user_id    = :userId
              AND memory_type = :memoryType
            ORDER BY created_at ASC
            LIMIT 1
            """, nativeQuery = true)
    Optional<UserMemory> findOldestByUserIdAndMemoryType(
            @Param("userId")     Long userId,
            @Param("memoryType") String memoryType);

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
