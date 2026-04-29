package org.jim.aichatservice.modelcatalog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.modelcatalog.dto.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for the model_catalog dictionary (L3 of the context-window
 * resolution chain — see ai-chat-agent约束 #57).
 *
 * <p>Caching strategy: per-provider snapshots are held in a {@link ConcurrentHashMap}
 * with a 5-minute TTL.  Write operations (create/update/delete + future admin)
 * call {@link #invalidateLocalCache} synchronously and then fire the Python
 * cache invalidation broadcast asynchronously (mirrors the apiconfig module).
 *
 * <p>The cache is intentionally simple — Caffeine would add a dependency for
 * negligible benefit since the entire table fits in &lt;200 rows and resolution
 * latency is dominated by the Python-side TTL cache.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ModelCatalogService {

    /** Soft TTL for the per-provider snapshot cache. */
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    /**
     * Sentinel cache key for the cross-provider snapshot used by the
     * {@code provider=custom} fallback path.  Lower-cased provider names
     * cannot contain double underscores by validation, so collision is
     * structurally impossible.
     */
    private static final String CACHE_KEY_ALL_PROVIDERS = "__all__";

    private final ModelCatalogRepository catalogRepository;
    private final ModelCatalogUnknownRepository unknownRepository;
    private final TokenService tokenService;
    @Qualifier("agentRestClient")
    private final RestClient agentRestClient;

    /** key=provider (lowercased) → (snapshot, loadedAt) */
    private final Map<String, CacheSlot> providerCache = new ConcurrentHashMap<>();

    /** Atomic snapshot for cache slots so readers never observe a torn write. */
    private record CacheSlot(List<ModelCatalogEntry> entries, Instant loadedAt) {}

    // ─── Resolution ─────────────────────────────────────────────────────────

    /**
     * Resolve {@code (provider, model)} → context window using the L3 dictionary.
     * Returns a {@link ModelCatalogResolveResponse#miss()} when no row matches;
     * the caller (Python agent) then falls back to its offline {@code _TABLE}.
     */
    @Transactional(readOnly = true, timeout = 5)
    public ModelCatalogResolveResponse resolve(String provider, String model) {
        if (provider == null || provider.isBlank() || model == null || model.isBlank()) {
            return ModelCatalogResolveResponse.miss();
        }
        String providerLower = provider.toLowerCase();
        Optional<ModelCatalogEntry> hit;
        if ("custom".equalsIgnoreCase(providerLower)) {
            // 'custom' semantically means "user-supplied proxy of unknown
            // upstream" — skip the per-provider lookup (which would only see
            // generic regex catch-all rows filed under provider=custom and
            // immediately return a low-fidelity hit) and search the merged
            // cross-provider snapshot directly.  The merged snapshot is sorted
            // by priority/length so a high-fidelity exact/prefix row registered
            // under the canonical upstream (e.g. (alibaba, qwen3.6-plus,
            // prefix, priority=100)) wins over a generic regex catch-all
            // (e.g. (custom, (?i)qwen.*-plus, regex, priority=200)).  The
            // catch-all rules still serve as last resort because they live
            // in the same merged snapshot.
            hit = ModelCatalogResolver.resolve(loadAllProvidersSnapshot(), model);
        } else {
            // Known provider: try its dedicated bucket first (highest fidelity
            // — operator-curated rows for that exact provider win).
            hit = ModelCatalogResolver.resolve(loadProviderSnapshot(providerLower), model);
            if (hit.isEmpty()) {
                // Cross-provider name-based fallback — covers cases where the
                // request provider is not in the catalog but the model name is
                // (e.g. an internal proxy reporting provider=qianwen for
                // qwen3.6-plus that lives under provider=alibaba).
                hit = ModelCatalogResolver.resolve(loadAllProvidersSnapshot(), model);
            }
        }
        return hit.map(e -> new ModelCatalogResolveResponse(
                        e.getContextWindow(), e.getSource(), e.getPattern(), e.getPatternType()))
                  .orElseGet(ModelCatalogResolveResponse::miss);
    }

    private List<ModelCatalogEntry> loadProviderSnapshot(String providerLower) {
        CacheSlot slot = providerCache.get(providerLower);
        if (slot != null && Duration.between(slot.loadedAt(), Instant.now()).compareTo(CACHE_TTL) < 0) {
            return slot.entries();
        }
        List<ModelCatalogEntry> fresh = catalogRepository.findEnabledByProvider(providerLower);
        providerCache.put(providerLower, new CacheSlot(fresh, Instant.now()));
        return fresh;
    }

    /**
     * Snapshot of the entire enabled catalog, keyed by {@link #CACHE_KEY_ALL_PROVIDERS}.
     * Used only by the {@code provider=custom} cross-provider fallback path.
     * Honours the same {@link #CACHE_TTL} as per-provider snapshots and is
     * cleared by {@link #invalidateLocalCache} on any write.
     */
    private List<ModelCatalogEntry> loadAllProvidersSnapshot() {
        CacheSlot slot = providerCache.get(CACHE_KEY_ALL_PROVIDERS);
        if (slot != null && Duration.between(slot.loadedAt(), Instant.now()).compareTo(CACHE_TTL) < 0) {
            return slot.entries();
        }
        // Resolver-optimised ordering (priority ASC, LENGTH DESC, provider ASC)
        // so the merged scan honours global priority — see
        // ModelCatalogRepository.findAllEnabledForResolution().  The admin /
        // bootstrap path uses findAllEnabled() with display ordering instead.
        List<ModelCatalogEntry> fresh = catalogRepository.findAllEnabledForResolution();
        providerCache.put(CACHE_KEY_ALL_PROVIDERS, new CacheSlot(fresh, Instant.now()));
        return fresh;
    }

    // ─── Bootstrap & listing ───────────────────────────────────────────────

    @Transactional(readOnly = true, timeout = 30)
    public List<ModelCatalogEntryResponse> listAll() {
        return catalogRepository.findAllEnabled().stream()
                .map(ModelCatalogEntryResponse::from)
                .toList();
    }

    // ─── Unknown observations ──────────────────────────────────────────────

    /**
     * Record (or increment) an observation that the Python agent could not
     * resolve.  Atomic upsert — see core constraint #9.
     */
    @Transactional(timeout = 10)
    public void reportUnknown(String provider, String model) {
        unknownRepository.upsert(provider, model, Instant.now());
        log.debug("model_catalog unknown observed, provider={} model={}", provider, model);
    }

    @Transactional(readOnly = true, timeout = 30)
    public List<ModelCatalogUnknownResponse> listRecentUnknowns(Duration window) {
        Instant since = Instant.now().minus(window);
        return unknownRepository.findTopRecent(since).stream()
                .map(ModelCatalogUnknownResponse::from)
                .toList();
    }

    // ─── Cache invalidation ────────────────────────────────────────────────

    /** Clear local snapshot cache; call after any write to the catalog. */
    public void invalidateLocalCache() {
        providerCache.clear();
        log.info("model_catalog local cache invalidated");
    }

    /**
     * Asynchronously notify the Python agent to drop its catalog cache.
     * Failures are logged only — Python's own TTL ensures eventual consistency.
     *
     * <p>Uses an internal service token (no uid) since the catalog is global,
     * not per-user — diverges from the apiconfig pattern intentionally.
     */
    @Async
    public void invalidatePythonCacheAsync() {
        String token = tokenService.generateInternalServiceToken();
        try {
            agentRestClient.post()
                    .uri("/api/v1/model-catalog/cache/invalidate")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toBodilessEntity();
            log.info("python model_catalog cache invalidated");
        } catch (RestClientException e) {
            log.warn("python model_catalog cache invalidation failed: {}", e.getMessage());
        }
    }
}
