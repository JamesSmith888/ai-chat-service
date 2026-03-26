package org.jim.aichatservice.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserSubscriptionRepository extends JpaRepository<UserSubscription, Long> {

    List<UserSubscription> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<UserSubscription> findByIdAndUserId(Long id, Long userId);

    /**
     * Batch-fetch subscriptions whose next scheduled execution is now or in the past,
     * limited to 50 rows per tick to prevent thundering herd.
     */
    @Query("""
            SELECT s FROM UserSubscription s
            WHERE s.enabled = TRUE
              AND s.nextExecuteAt <= :now
            ORDER BY s.nextExecuteAt
            LIMIT 50
            """)
    List<UserSubscription> findDueSubscriptions(@Param("now") Instant now);

    boolean existsByUserIdAndName(Long userId, String name);

    @Modifying
    @Query("DELETE FROM UserSubscription s WHERE s.id = :id AND s.user.id = :userId")
    int deleteByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);
}
