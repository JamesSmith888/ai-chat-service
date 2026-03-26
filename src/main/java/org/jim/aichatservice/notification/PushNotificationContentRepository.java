package org.jim.aichatservice.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PushNotificationContentRepository
        extends JpaRepository<PushNotificationContent, Long> {

    Page<PushNotificationContent> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    long countByUserIdAndReadFalse(Long userId);

    @Modifying
    @Query("UPDATE PushNotificationContent c SET c.read = TRUE WHERE c.id = :id AND c.user.id = :userId")
    int markReadByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    @Modifying
    @Query("UPDATE PushNotificationContent c SET c.read = TRUE WHERE c.user.id = :userId")
    void markAllReadByUserId(@Param("userId") Long userId);
}
