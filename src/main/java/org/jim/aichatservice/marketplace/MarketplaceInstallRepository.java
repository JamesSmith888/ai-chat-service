package org.jim.aichatservice.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface MarketplaceInstallRepository extends JpaRepository<MarketplaceInstall, UUID> {

    boolean existsByUserIdAndItemId(Long userId, UUID itemId);

    void deleteByUserIdAndItemId(Long userId, UUID itemId);

    /**
     * Atomically deletes one install record and returns the number of rows removed
     * (0 or 1).  Callers should only call {@code decrementInstallCount} when the
     * return value is {@code > 0} to avoid double-decrementing on concurrent requests.
     */
    @Modifying
    @Query("DELETE FROM MarketplaceInstall i WHERE i.user.id = :userId AND i.item.id = :itemId")
    int deleteAndCountByUserIdAndItemId(@Param("userId") Long userId, @Param("itemId") UUID itemId);

    @Query("SELECT i.item.id FROM MarketplaceInstall i WHERE i.user.id = :userId")
    List<UUID> findItemIdsByUserId(Long userId);
}
