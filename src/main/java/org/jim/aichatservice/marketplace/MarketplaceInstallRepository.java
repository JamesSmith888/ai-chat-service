package org.jim.aichatservice.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface MarketplaceInstallRepository extends JpaRepository<MarketplaceInstall, UUID> {

    boolean existsByUserIdAndItemId(Long userId, UUID itemId);

    void deleteByUserIdAndItemId(Long userId, UUID itemId);

    @Query("SELECT i.item.id FROM MarketplaceInstall i WHERE i.user.id = :userId")
    List<UUID> findItemIdsByUserId(Long userId);
}
