package org.jim.aichatservice.quota;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "anonymous_quotas")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnonymousQuota {

    @Id
    @Column(name = "device_id", length = 64)
    private String deviceId;

    @Setter
    @Column(name = "message_count", nullable = false)
    @Builder.Default
    private int messageCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
