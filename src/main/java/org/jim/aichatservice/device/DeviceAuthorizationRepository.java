package org.jim.aichatservice.device;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DeviceAuthorizationRepository extends JpaRepository<DeviceAuthorization, UUID> {

    /**
     * Find all active (non-revoked, non-expired) authorizations where the given user owns the device.
     */
    @Query("""
        SELECT da FROM DeviceAuthorization da
        WHERE da.owner.id = :ownerId
          AND da.revokedAt IS NULL
          AND (da.expiresAt IS NULL OR da.expiresAt > :now)
        ORDER BY da.createdAt DESC
        """)
    List<DeviceAuthorization> findActiveByOwner(@Param("ownerId") Long ownerId, @Param("now") Instant now);

    /**
     * Find all active authorizations where the given user is the controller.
     */
    @Query("""
        SELECT da FROM DeviceAuthorization da
        WHERE da.controller.id = :controllerId
          AND da.revokedAt IS NULL
          AND (da.expiresAt IS NULL OR da.expiresAt > :now)
        ORDER BY da.createdAt DESC
        """)
    List<DeviceAuthorization> findActiveByController(@Param("controllerId") Long controllerId, @Param("now") Instant now);

    /**
     * Check if a specific controller is authorized to access a specific device.
     */
    @Query("""
        SELECT COUNT(da) > 0 FROM DeviceAuthorization da
        WHERE da.controller.id = :controllerId
          AND da.deviceId = :deviceId
          AND da.revokedAt IS NULL
          AND (da.expiresAt IS NULL OR da.expiresAt > :now)
        """)
    boolean isAuthorized(
            @Param("controllerId") Long controllerId,
            @Param("deviceId") String deviceId,
            @Param("now") Instant now);

    /**
     * Find a pending pairing code authorization.
     */
    @Query("""
        SELECT da FROM DeviceAuthorization da
        WHERE da.pairingCode = :code
          AND da.revokedAt IS NULL
          AND da.expiresAt > :now
        """)
    Optional<DeviceAuthorization> findByPairingCode(@Param("code") String code, @Param("now") Instant now);

    /**
     * Atomically revoke an authorization by ID.
     */
    @Modifying
    @Query("""
        UPDATE DeviceAuthorization da
        SET da.revokedAt = :now, da.revokedBy = :revokedBy
        WHERE da.id = :id AND da.revokedAt IS NULL
        """)
    int revokeById(@Param("id") UUID id, @Param("now") Instant now, @Param("revokedBy") String revokedBy);

    /**
     * Revoke all active authorizations for a device (used on emergency disconnect).
     */
    @Modifying
    @Query("""
        UPDATE DeviceAuthorization da
        SET da.revokedAt = :now, da.revokedBy = :revokedBy
        WHERE da.deviceId = :deviceId AND da.revokedAt IS NULL
        """)
    int revokeAllByDeviceId(@Param("deviceId") String deviceId, @Param("now") Instant now, @Param("revokedBy") String revokedBy);

    /**
     * Check if same-account authorization already exists (for auto-granting).
     */
    @Query("""
        SELECT COUNT(da) > 0 FROM DeviceAuthorization da
        WHERE da.owner.id = :userId
          AND da.controller.id = :userId
          AND da.deviceId = :deviceId
          AND da.revokedAt IS NULL
          AND (da.expiresAt IS NULL OR da.expiresAt > :now)
        """)
    boolean hasSameAccountAuth(@Param("userId") Long userId, @Param("deviceId") String deviceId, @Param("now") Instant now);
}
