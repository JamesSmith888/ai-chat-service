package org.jim.aichatservice.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MarketplaceCategoryRepository extends JpaRepository<MarketplaceCategory, UUID> {

    List<MarketplaceCategory> findByItemTypeOrderBySortOrderAsc(String itemType);

    List<MarketplaceCategory> findAllByOrderBySortOrderAscItemTypeAsc();
}
