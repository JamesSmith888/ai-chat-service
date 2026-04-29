package org.jim.aichatservice.apiconfig;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.apiconfig.crypto.ApiKeyEncryptor;
import org.jim.aichatservice.apiconfig.dto.*;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.user.User;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
@Slf4j
@Service
@RequiredArgsConstructor
public class UserApiConfigService {

    private final UserApiConfigRepository repository;
    private final ApiKeyEncryptor encryptor;
    private final TokenService tokenService;
    @Qualifier("agentRestClient")
    private final RestClient agentRestClient;

    @Value("${agent.service-url:http://localhost:8001}")
    private String agentServiceUrl;

    /**
     * Create a new API key configuration for the user.
     *
     * <p>Unlike the old {@code /save} endpoint this is a pure INSERT — it never
     * overwrites an existing record.  The new config starts inactive; call
     * {@link #activate} to make it the active key for a conversation.
     *
     * <p>Multiple keys for the same provider are allowed since V10.
     */
    @Transactional(timeout = 30)
    public UserApiConfigResponse create(User user, UserApiConfigCreateRequest request) {
        String encryptedKey = encryptor.encrypt(request.apiKey());
        UserApiConfig config = UserApiConfig.builder()
                .user(user)
                .provider(request.provider())
                .encryptedApiKey(encryptedKey)
                .model(request.model())
                .baseUrl(request.baseUrl())
                .label(request.label())
                .supportsVision(request.supportsVision() != null ? request.supportsVision() : true)
                .enableThinking(request.enableThinking() != null ? request.enableThinking() : false)
                .visionModel(request.visionModel())
                .contextWindow(request.contextWindow())
                .active(false) // must be explicitly activated — no auto-activate
                .build();
        config = repository.save(config);
        log.info("api config created, userId={} provider={} id={}", user.getId(), request.provider(), config.getId());
        return toResponse(config);
    }

    /**
     * Update an existing API key configuration by ID.
     *
     * <p>Only the fields present in the request are modified.  {@code null}
     * values are ignored (keep existing).  The {@code active} state is NOT
     * changed here; use {@link #activate} / {@link #deactivateAll} instead.
     */
    @Transactional(timeout = 30)
    public UserApiConfigResponse update(User user, UserApiConfigUpdateRequest request) {
        UserApiConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("API config not found"));

        // API key: null or blank → keep existing
        if (StringUtils.hasText(request.apiKey())) {
            config.setEncryptedApiKey(encryptor.encrypt(request.apiKey()));
            config.setNeedsUpdate(false); // new key clears the flag
        }
        if (request.model() != null) {
            config.setModel(request.model());
        }
        // baseUrl: null means "don't change"; send empty string to explicitly clear it.
        if (request.baseUrl() != null) {
            String newBaseUrl = request.baseUrl().isBlank() ? null : request.baseUrl();
            // Changing base URL fixes a misconfigured endpoint — clear the stale flag.
            if (!java.util.Objects.equals(config.getBaseUrl(), newBaseUrl)) {
                config.setNeedsUpdate(false);
            }
            config.setBaseUrl(newBaseUrl);
        }
        // label: null means "don't change"; send empty string to explicitly clear it.
        if (request.label() != null) {
            config.setLabel(request.label().isBlank() ? null : request.label());
        }
        if (request.supportsVision() != null) {
            config.setSupportsVision(request.supportsVision());
        }
        if (request.enableThinking() != null) {
            config.setEnableThinking(request.enableThinking());
        }
        // visionModel: null = don't change; empty string = explicitly clear.
        if (request.visionModel() != null) {
            config.setVisionModel(request.visionModel().isBlank() ? null : request.visionModel());
        }
        // contextWindow: null = don't change; 0 = explicitly clear (revert to
        // auto-resolution by the Python agent); positive = user override.
        if (request.contextWindow() != null) {
            config.setContextWindow(request.contextWindow() == 0 ? null : request.contextWindow());
        }
        config.setUpdatedAt(Instant.now());
        config = repository.save(config);
        log.info("api config updated, userId={} id={} provider={}", user.getId(), config.getId(), config.getProvider());

        // Invalidate Python cache so the next chat request sees the updated key/model.
        invalidatePythonCacheAsync(String.valueOf(user.getId()));
        return toResponse(config);
    }

    @Transactional(readOnly = true)
    public UserApiConfigListResponse list(User user) {
        List<UserApiConfigResponse> configs = repository
                .findAllByUserIdOrderByCreatedAtAsc(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
        return new UserApiConfigListResponse(configs);
    }

    /**
     * Activate a config and deactivate all others (single-active invariant).
     *
     * <p>Implemented as a single atomic UPDATE statement so concurrent activate
     * calls converge to exactly one active row — see AGENTS.md core constraint #9.</p>
     */
    @Transactional(timeout = 30)
    public UserApiConfigResponse activate(User user, UserApiConfigActivateRequest request) {
        // Verify ownership before mutating; throw 400 rather than silently no-op.
        UserApiConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("API config not found"));

        repository.atomicActivate(user.getId(), config.getId(), Instant.now());
        // Re-read to get the freshly persisted state (active=true, updatedAt=now).
        config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("API config not found"));

        log.info("api config activated, userId={} id={} provider={}", user.getId(), config.getId(), config.getProvider());
        UserApiConfigResponse response = toResponse(config);

        invalidatePythonCacheAsync(String.valueOf(user.getId()));

        return response;
    }

    /**
     * Deactivates all configs for the user ("use platform default" mode).
     * Does not delete anything; the user can re-activate a config at any time.
     */
    @Transactional(timeout = 30)
    public void deactivateAll(User user) {
        repository.deactivateAllByUserId(user.getId());
        log.info("all api configs deactivated, userId={}", user.getId());
        invalidatePythonCacheAsync(String.valueOf(user.getId()));
    }

    @Transactional(timeout = 30)
    public void delete(User user, UserApiConfigDeleteRequest request) {
        UserApiConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("API config not found"));
        repository.delete(config);
        log.info("api config deleted, userId={} id={} provider={}", user.getId(), request.id(), config.getProvider());
    }

    @Transactional(readOnly = true)
    public UserApiConfigResponse getActive(User user) {
        return repository.findByUserIdAndActiveTrue(user.getId())
                .map(this::toResponse)
                .orElse(null);
    }

    // ── Internal (Python agent) methods ─────────────────────────────────────

    /**
     * Returns the active config with the decrypted API key.
     * Only called by the Python agent via internal JWT.
     */
    @Transactional(readOnly = true)
    public UserApiConfigInternalResponse getActiveForInternal(Long userId) {
        return repository.findByUserIdAndActiveTrue(userId)
                .map(this::toInternalResponse)
                .orElse(null);
    }

    /**
     * Returns ALL configs for a user with decrypted API keys.
     *
     * <p>Called by the Python agent to discover non-active configs that may
     * serve as image-generation backends (cross-provider image gen).
     * Active config is listed first, then the rest ordered by creation time.
     *
     * <p>Configs whose keys fail decryption are silently skipped.
     */
    @Transactional(readOnly = true)
    public List<UserApiConfigInternalResponse> listAllForInternal(Long userId) {
        return repository.findAllByUserIdOrderByCreatedAtAsc(userId).stream()
                .sorted((a, b) -> {
                    // Active first, then by createdAt ascending.
                    if (a.isActive() != b.isActive()) return a.isActive() ? -1 : 1;
                    return a.getCreatedAt().compareTo(b.getCreatedAt());
                })
                .map(this::toInternalResponse)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /**
     * Returns the decrypted config for a specific config ID.
     *
     * <p>Called by the Python agent when the Flutter client sends a
     * {@code config_id} in the chat request (per-conversation key selection).
     * Ownership is enforced: the config must belong to {@code userId}.
     *
     * @return null  if not found or does not belong to the user
     */
    @Transactional(readOnly = true)
    public UserApiConfigInternalResponse getByIdForInternal(Long userId, UUID configId) {
        return repository.findByIdAndUserId(configId, userId)
                .map(this::toInternalResponse)
                .orElse(null);
    }

    /**
     * Flags the active config as needing an update.
     * Called by the Python agent when it receives an authentication error from the LLM provider.
     */
    @Transactional(timeout = 30)
    public void flagActiveAsNeedsUpdate(Long userId) {
        repository.flagActiveAsNeedsUpdate(userId);
        log.warn("api config flagged as needs_update, userId={}", userId);
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    /**
     * Asynchronously invalidates the Python agent's API config cache for the user.
     * Failures are logged but do not affect the save operation.
     *
     * <p>Uses a user-scoped internal JWT (with {@code uid} claim) so the Python endpoint
     * can identify which user's cache to clear without relying on a forgeable
     * {@code X-User-Id} header (OWASP A01).
     */
    @Async
    public void invalidatePythonCacheAsync(String userId) {
        String token = tokenService.generateInternalTokenForUser(userId);
        try {
            agentRestClient.post()
                    .uri("/api/v1/apiconfig/cache/invalidate")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toBodilessEntity();
            log.info("python api config cache invalidated, userId={}", userId);
        } catch (RestClientException e) {
            log.warn("python api config cache invalidation failed, userId={} error={}", userId, e.getMessage());
        }
    }

    private UserApiConfigResponse toResponse(UserApiConfig config) {
        return new UserApiConfigResponse(
                config.getId(),
                config.getProvider(),
                safeMaskApiKey(config),
                config.getModel(),
                config.getBaseUrl(),
                config.getLabel(),
                config.isActive(),
                config.isNeedsUpdate(),
                config.isSupportsVision(),
                config.isEnableThinking(),
                config.getVisionModel(),
                config.getContextWindow(),
                config.getCreatedAt(),
                config.getUpdatedAt()
        );
    }

    /**
     * Decrypt-then-mask the API key, falling back to a placeholder if decryption
     * fails (e.g. {@code API_KEY_ENCRYPTION_SECRET} was rotated).  Avoids surfacing
     * cipher-layer exceptions to callers — the operator can still list / rename /
     * delete the broken entry from the UI.
     */
    private String safeMaskApiKey(UserApiConfig config) {
        try {
            return ApiKeyEncryptor.mask(encryptor.decrypt(config.getEncryptedApiKey()));
        } catch (ApiKeyEncryptor.ApiKeyDecryptionException e) {
            log.warn("Failed to decrypt API key for masking, configId={} reason={}",
                    config.getId(), e.getMessage());
            return "****decrypt-failed****";
        }
    }

    /**
     * Decrypt and map a config entity to the internal response DTO.
     * Returns null when decryption fails (caller must filter).
     */
    private UserApiConfigInternalResponse toInternalResponse(UserApiConfig c) {
        try {
            return new UserApiConfigInternalResponse(
                    c.getId(),
                    c.getProvider(),
                    encryptor.decrypt(c.getEncryptedApiKey()),
                    c.getModel(),
                    c.getBaseUrl(),
                    c.isSupportsVision(),
                    c.isEnableThinking(),
                    c.getVisionModel(),
                    c.getContextWindow()
            );
        } catch (ApiKeyEncryptor.ApiKeyDecryptionException e) {
            log.error("Failed to decrypt API key for configId={}", c.getId(), e);
            return null;
        }
    }
}
