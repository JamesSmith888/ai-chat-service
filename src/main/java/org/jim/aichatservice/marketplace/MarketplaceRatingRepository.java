package org.jim.aichatservice.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MarketplaceRatingRepository extends JpaRepository<MarketplaceRating, UUID> {

    Optional<MarketplaceRating> findByUserIdAndItemId(Long userId, UUID itemId);
}
