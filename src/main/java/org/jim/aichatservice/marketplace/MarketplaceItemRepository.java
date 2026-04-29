package org.jim.aichatservice.marketplace;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MarketplaceItemRepository extends JpaRepository<MarketplaceItem, UUID> {

    /**
     * Paginated list with optional filters. The caller provides the actual sort
     * order via {@link Pageable} (e.g. by installCount, createdAt, or ratingSum).
     */
    @Query(value = """
            SELECT m FROM MarketplaceItem m
            LEFT JOIN FETCH m.category
            WHERE m.status = 'active'
            AND (:itemType IS NULL OR m.itemType = :itemType)
            AND (:categoryId IS NULL OR m.category.id = :categoryId)
            AND (:keyword IS NULL
                 OR LOWER(m.displayName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) ESCAPE '\\'
                 OR LOWER(m.shortDescription) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) ESCAPE '\\'
                 OR LOWER(m.author) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) ESCAPE '\\'
                 OR LOWER(m.tags) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) ESCAPE '\\')
            """,
           countQuery = """
            SELECT COUNT(m) FROM MarketplaceItem m
            WHERE m.status = 'active'
            AND (:itemType IS NULL OR m.itemType = :itemType)
            AND (:categoryId IS NULL OR m.category.id = :categoryId)
            AND (:keyword IS NULL
                 OR LOWER(m.displayName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) ESCAPE '\\'
                 OR LOWER(m.shortDescription) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) ESCAPE '\\'
                 OR LOWER(m.author) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) ESCAPE '\\'
                 OR LOWER(m.tags) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) ESCAPE '\\')
            """)
    Page<MarketplaceItem> findByFilters(
            @Param("itemType") String itemType,
            @Param("categoryId") UUID categoryId,
            @Param("keyword") String keyword,
            Pageable pageable);

    /**
     * Featured items, ordered by install count descending.
     * Returns a maximum of {@code limit} results.
     */
    @Query("""
            SELECT m FROM MarketplaceItem m
            LEFT JOIN FETCH m.category
            WHERE m.status = 'active'
            AND m.featured = TRUE
            AND (:itemType IS NULL OR m.itemType = :itemType)
            ORDER BY m.installCount DESC
            """)
    List<MarketplaceItem> findFeatured(@Param("itemType") String itemType, Pageable pageable);

    Optional<MarketplaceItem> findByIdAndStatus(UUID id, String status);

    boolean existsByItemTypeAndName(String itemType, String name);

    Optional<MarketplaceItem> findByItemTypeAndName(String itemType, String name);

    // ── Atomic counter updates ────────────────────────────────────────────

    @Modifying
    @Query("UPDATE MarketplaceItem m SET m.installCount = m.installCount + 1 WHERE m.id = :id")
    void incrementInstallCount(@Param("id") UUID id);

    @Modifying
    @Query("UPDATE MarketplaceItem m SET m.installCount = m.installCount - 1 WHERE m.id = :id AND m.installCount > 0")
    int decrementInstallCount(@Param("id") UUID id);

    /**
     * Atomically adjust rating counters.
     * Use {@code countDelta = 1} for a new rating, {@code 0} for an update.
     */
    @Modifying
    @Query("""
            UPDATE MarketplaceItem m
            SET m.ratingSum   = m.ratingSum   + :ratingDelta,
                m.ratingCount = m.ratingCount + :countDelta
            WHERE m.id = :id
            """)
    void adjustRatingCounters(
            @Param("id") UUID id,
            @Param("ratingDelta") long ratingDelta,
            @Param("countDelta") long countDelta);

    /**
     * Recalculate rating_sum and rating_count from source data.
     * Used after an upsert to maintain accurate aggregates without races.
     */
    @Modifying
    @Query(value = """
            UPDATE marketplace_items
            SET rating_sum   = COALESCE((SELECT SUM(rating)  FROM marketplace_ratings WHERE item_id = :id), 0),
                rating_count = COALESCE((SELECT COUNT(*)     FROM marketplace_ratings WHERE item_id = :id), 0)
            WHERE id = :id
            """, nativeQuery = true)
    void recalculateRatingCounters(@Param("id") UUID id);
}
