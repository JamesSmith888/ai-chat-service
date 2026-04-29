package org.jim.aichatservice.modelcatalog;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Aggregation row for {@code (provider, model)} pairs that the Python agent
 * encountered at runtime but could NOT resolve via {@link ModelCatalogEntry}
 * (i.e. ended up with {@code context_window_source=unknown}).
 *
 * <p>Operators consult the latest top-N rows (admin endpoint) to decide
 * which models to add to {@link ModelCatalogEntry} via Flyway PR.  Concurrent
 * upserts use {@code INSERT ... ON CONFLICT DO UPDATE} (core constraint #9
 * — atomic writes).
 */
@Entity
@Table(name = "model_catalog_unknown_observations")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ModelCatalogUnknown {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "provider", nullable = false, length = 64)
    private String provider;

    @Column(name = "model", nullable = false, length = 255)
    private String model;

    @Column(name = "observation_count", nullable = false)
    private Long observationCount;

    @Column(name = "first_seen", nullable = false, updatable = false)
    private Instant firstSeen;

    @Column(name = "last_seen", nullable = false)
    private Instant lastSeen;
}
