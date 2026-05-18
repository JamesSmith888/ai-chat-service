package org.jim.aichatservice.systemsettings;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Global platform-level admin setting.
 *
 * <p>Unlike {@code UserPreference} (per-user), this table stores
 * system-wide configuration knobs that only admins can change.
 * The Python agent reads these at startup and periodically to overlay
 * onto its env-var defaults.
 */
@Entity
@Table(name = "system_settings")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SystemSetting {

    @Id
    @Column(name = "setting_key", nullable = false, length = 64)
    private String settingKey;

    @Setter
    @Column(name = "setting_value", nullable = false, length = 512)
    private String settingValue;

    @Column(name = "category", nullable = false, length = 32)
    private String category;

    @Column(name = "value_type", nullable = false, length = 16)
    private String valueType;

    @Setter
    @Column(name = "description", length = 512)
    private String description;

    @Setter
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Setter
    @Column(name = "updated_by")
    private Long updatedBy;

    @PrePersist
    @PreUpdate
    void touch() {
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }
}
