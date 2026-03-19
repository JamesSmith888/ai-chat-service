package org.jim.aichatservice.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface MarketplaceInstallRepository extends JpaRepository<MarketplaceInstall, UUID> {

    boolean existsByUserIdAndItemId(Long userId, UUID itemId);

    void deleteByUserIdAndItemId(Long userId, UUID itemId);
}
