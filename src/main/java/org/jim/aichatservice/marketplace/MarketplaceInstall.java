package org.jim.aichatservice.marketplace;

import jakarta.persistence.*;
import lombok.*;
import org.jim.aichatservice.user.User;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "marketplace_installs",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "item_id"})
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketplaceInstall {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false, updatable = false)
    private MarketplaceItem item;

    @Column(name = "installed_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant installedAt = Instant.now();
}
