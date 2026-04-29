package org.jim.aichatservice.websearch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.apiconfig.crypto.ApiKeyEncryptor;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.user.User;
import org.jim.aichatservice.websearch.dto.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserSearchConfigService {

    private final UserSearchConfigRepository repository;
    private final ApiKeyEncryptor encryptor;
    private final TokenService tokenService;
    @Qualifier("agentRestClient")
    private final RestClient agentRestClient;

    @Value("${agent.service-url:http://localhost:8001}")
    private String agentServiceUrl;

    /**
     * Save (upsert) a web search config for the given provider.
     *
     * <p>If a config for the same (user, provider) already exists its API key
     * is updated and it becomes active (all others deactivated).  Otherwise a
     * new record is created and activated immediately.
     */
    @Transactional(timeout = 30)
    public UserSearchConfigResponse save(User user, UserSearchConfigSaveRequest request) {
        String encryptedKey = encryptor.encrypt(request.apiKey());

        // Deactivate any existing active config first (single-active invariant)
        repository.deactivateAllByUserId(user.getId());

        UserSearchConfig config = repository
                .findByUserIdAndProvider(user.getId(), request.provider())
                .orElse(null);

        if (config != null) {
            // Update existing record
            config.setEncryptedApiKey(encryptedKey);
            config.setActive(true);
            config.setUpdatedAt(Instant.now());
            config = repository.save(config);
            log.info("web search config updated, userId={} provider={}", user.getId(), request.provider());
        } else {
            // Create new record
            config = UserSearchConfig.builder()
                    .user(user)
                    .provider(request.provider())
                    .encryptedApiKey(encryptedKey)
                    .active(true)
                    .build();
            config = repository.save(config);
            log.info("web search config created, userId={} provider={} id={}", user.getId(), request.provider(), config.getId());
        }

        invalidatePythonCacheAsync(String.valueOf(user.getId()));
        return toResponse(config);
    }

    @Transactional(readOnly = true)
    public UserSearchConfigListResponse list(User user) {
        List<UserSearchConfigResponse> configs = repository
                .findAllByUserIdOrderByCreatedAtAsc(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
        return new UserSearchConfigListResponse(configs);
    }

    /**
     * Activate a specific config; deactivate all others.
     */
    @Transactional(timeout = 30)
    public UserSearchConfigResponse activate(User user, UserSearchConfigActivateRequest request) {
        UserSearchConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("Web search config not found"));

        repository.deactivateAllByUserId(user.getId());
        config.setActive(true);
        config.setUpdatedAt(Instant.now());
        config = repository.save(config);

        log.info("web search config activated, userId={} id={} provider={}", user.getId(), config.getId(), config.getProvider());
        invalidatePythonCacheAsync(String.valueOf(user.getId()));
        return toResponse(config);
    }

    /**
     * Deactivate all configs for the user (revert to DuckDuckGo / server default).
     */
    @Transactional(timeout = 30)
    public void deactivateAll(User user) {
        repository.deactivateAllByUserId(user.getId());
        log.info("all web search configs deactivated, userId={}", user.getId());
        invalidatePythonCacheAsync(String.valueOf(user.getId()));
    }

    @Transactional(timeout = 30)
    public void delete(User user, UserSearchConfigDeleteRequest request) {
        UserSearchConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("Web search config not found"));
        repository.delete(config);
        log.info("web search config deleted, userId={} id={} provider={}", user.getId(), request.id(), config.getProvider());
        invalidatePythonCacheAsync(String.valueOf(user.getId()));
    }

    @Transactional(readOnly = true)
    public UserSearchConfigResponse getActive(User user) {
        return repository.findByUserIdAndActiveTrue(user.getId())
                .map(this::toResponse)
                .orElse(null);
    }

    // ── Internal (Python agent) methods ─────────────────────────────────────

    /**
     * Returns the active config with the DECRYPTED API key.
     * Only accessible to the Python agent via the internal JWT.
     */
    @Transactional(readOnly = true)
    public UserSearchConfigInternalResponse getActiveForInternal(Long userId) {
        return repository.findByUserIdAndActiveTrue(userId)
                .map(c -> {
                    try {
                        return new UserSearchConfigInternalResponse(
                                c.getId(),
                                c.getProvider(),
                                encryptor.decrypt(c.getEncryptedApiKey())
                        );
                    } catch (ApiKeyEncryptor.ApiKeyDecryptionException e) {
                        log.error("Failed to decrypt search API key for configId={}", c.getId(), e);
                        return null;
                    }
                })
                .orElse(null);
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    /**
     * Asynchronously invalidates the Python agent's web search config cache.
     * Failures are logged but do not affect the main operation.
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
                    .uri("/api/v1/websearch/cache/invalidate")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toBodilessEntity();
            log.info("python web search config cache invalidated, userId={}", userId);
        } catch (RestClientException e) {
            log.warn("python web search cache invalidation failed, userId={} error={}", userId, e.getMessage());
        }
    }

    private UserSearchConfigResponse toResponse(UserSearchConfig config) {
        String maskedKey;
        try {
            maskedKey = ApiKeyEncryptor.mask(encryptor.decrypt(config.getEncryptedApiKey()));
        } catch (ApiKeyEncryptor.ApiKeyDecryptionException e) {
            log.warn("Failed to decrypt search API key for masking, configId={} reason={}",
                    config.getId(), e.getMessage());
            maskedKey = "****decrypt-failed****";
        }
        return new UserSearchConfigResponse(
                config.getId(),
                config.getProvider(),
                maskedKey,
                config.isActive(),
                config.getCreatedAt(),
                config.getUpdatedAt()
        );
    }
}
