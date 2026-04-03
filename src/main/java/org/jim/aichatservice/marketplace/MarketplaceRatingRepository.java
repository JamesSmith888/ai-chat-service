package org.jim.aichatservice.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface MarketplaceRatingRepository extends JpaRepository<MarketplaceRating, UUID> {

    Optional<MarketplaceRating> findByUserIdAndItemId(Long userId, UUID itemId);

    /**
     * Atomic upsert: insert a new rating, or update the existing one for this user+item pair.
     * Eliminates the read-modify-write race present in the previous check-then-insert approach.
     */
    @Modifying
    @Query(value = """
            INSERT INTO marketplace_ratings (id, user_id, item_id, rating, created_at)
            VALUES (gen_random_uuid(), :userId, :itemId, :rating, NOW())
            ON CONFLICT (user_id, item_id) DO UPDATE
                SET rating = EXCLUDED.rating
            """, nativeQuery = true)
    void upsertRating(
            @Param("userId")  Long userId,
            @Param("itemId")  UUID itemId,
            @Param("rating")  int rating);
}
