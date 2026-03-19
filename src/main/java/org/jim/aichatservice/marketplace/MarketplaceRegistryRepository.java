package org.jim.aichatservice.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MarketplaceRegistryRepository extends JpaRepository<MarketplaceRegistry, UUID> {

    List<MarketplaceRegistry> findAllByOrderBySortOrderAsc();
}
