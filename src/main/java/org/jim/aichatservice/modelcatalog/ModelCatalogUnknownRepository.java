package org.jim.aichatservice.modelcatalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * Aggregation store for unresolved (provider, model) observations.
 *
 * <p>Upserts are performed via a native {@code INSERT ... ON CONFLICT DO UPDATE}
 * statement to guarantee atomic counter increments under concurrent traffic
 * (core constraint #9).  Read paths support an admin top-N feed.
 */
@Repository
public interface ModelCatalogUnknownRepository extends JpaRepository<ModelCatalogUnknown, Long> {

    @Modifying
    @Query(value = "INSERT INTO model_catalog_unknown_observations "
            + "  (provider, model, observation_count, first_seen, last_seen) "
            + "VALUES (:provider, :model, 1, :now, :now) "
            + "ON CONFLICT (provider, model) DO UPDATE SET "
            + "  observation_count = model_catalog_unknown_observations.observation_count + 1, "
            + "  last_seen = EXCLUDED.last_seen",
           nativeQuery = true)
    void upsert(@Param("provider") String provider,
                @Param("model") String model,
                @Param("now") Instant now);

    @Query("SELECT u FROM ModelCatalogUnknown u WHERE u.lastSeen >= :since "
            + "ORDER BY u.observationCount DESC, u.lastSeen DESC")
    List<ModelCatalogUnknown> findTopRecent(@Param("since") Instant since);
}
