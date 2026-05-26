package org.jim.aichatservice.device;

import jakarta.persistence.*;
import lombok.*;
import org.jim.aichatservice.user.User;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "device_authorizations")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceAuthorization {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_user_id", nullable = false, updatable = false)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "controller_user_id", nullable = false, updatable = false)
    private User controller;

    @Column(name = "device_id", nullable = false, length = 64)
    private String deviceId;

    @Column(name = "device_name", length = 128)
    private String deviceName;

    @Column(name = "grant_type", nullable = false, length = 16)
    @Builder.Default
    private String grantType = "permanent";

    @Column(name = "pairing_code", length = 8)
    private String pairingCode;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Setter
    @Column(name = "revoked_by", length = 16)
    private String revokedBy;

    public boolean isActive() {
        if (revokedAt != null) return false;
        if (expiresAt != null && expiresAt.isBefore(Instant.now())) return false;
        return true;
    }
}
