package org.jim.aichatservice.modelcatalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Read/write access to {@link ModelCatalogEntry}.
 *
 * <p>Resolution itself is performed in {@link ModelCatalogResolver} (pure Java,
 * unit-testable in isolation) — repository only fans out the candidate
 * (provider, enabled) slice, ordered by priority for deterministic match.
 */
@Repository
public interface ModelCatalogRepository extends JpaRepository<ModelCatalogEntry, Long> {

    /** Snapshot of all enabled rows for a provider, priority-asc + length-desc for stable matching. */
    @Query("SELECT e FROM ModelCatalogEntry e WHERE e.provider = :provider AND e.enabled = true "
            + "ORDER BY e.priority ASC, LENGTH(e.pattern) DESC")
    List<ModelCatalogEntry> findEnabledByProvider(@Param("provider") String provider);

    /** Bootstrap snapshot for the Python client (load-once at startup). */
    @Query("SELECT e FROM ModelCatalogEntry e WHERE e.enabled = true "
            + "ORDER BY e.provider ASC, e.priority ASC, LENGTH(e.pattern) DESC")
    List<ModelCatalogEntry> findAllEnabled();

    /**
     * Cross-provider snapshot ordered for the resolver fallback (constraint: name-based
     * match should prefer high-fidelity exact/prefix rows over generic regex catch-alls
     * regardless of which provider they were filed under).  Sort key:
     * {@code priority ASC, LENGTH(pattern) DESC, provider ASC} so a
     * {@code (alibaba, qwen3.6-plus, prefix, priority=100)} row beats a
     * {@code (custom, (?i)qwen.*-plus, regex, priority=200)} row when the
     * request comes in as {@code provider=custom}.
     */
    @Query("SELECT e FROM ModelCatalogEntry e WHERE e.enabled = true "
            + "ORDER BY e.priority ASC, LENGTH(e.pattern) DESC, e.provider ASC")
    List<ModelCatalogEntry> findAllEnabledForResolution();

    Optional<ModelCatalogEntry> findByProviderAndPatternAndPatternType(String provider, String pattern, String patternType);
}
