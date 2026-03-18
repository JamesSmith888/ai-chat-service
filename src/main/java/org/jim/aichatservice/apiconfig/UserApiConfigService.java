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
     * Save (upsert) an API config for the given provider.
     * If one already exists for this provider, it is overwritten.
     * The saved config is automatically activated and all others deactivated.
     */
    @Transactional
    public UserApiConfigResponse save(User user, UserApiConfigSaveRequest request) {
        UserApiConfig config = repository.findByUserIdAndProvider(user.getId(), request.provider())
                .orElse(null);

        if (config == null) {
            // New config: API key is mandatory
            if (!StringUtils.hasText(request.apiKey())) {
                throw new BadRequestException("API key is required for new configurations");
            }
            String encryptedKey = encryptor.encrypt(request.apiKey());
            config = UserApiConfig.builder()
                    .user(user)
                    .provider(request.provider())
                    .encryptedApiKey(encryptedKey)
                    .model(request.model())
                    .baseUrl(request.baseUrl())
                    .displayName(request.displayName())
                    .supportsVision(request.supportsVision() != null ? request.supportsVision() : true)
                    .build();
        } else {
            // Update: null/blank apiKey means keep existing encrypted key
            String encryptedKey = StringUtils.hasText(request.apiKey())
                    ? encryptor.encrypt(request.apiKey())
                    : config.getEncryptedApiKey();
            config.setEncryptedApiKey(encryptedKey);
            config.setModel(request.model());
            config.setBaseUrl(request.baseUrl());
            config.setDisplayName(request.displayName());
            config.setNeedsUpdate(false);
            if (request.supportsVision() != null) {
                config.setSupportsVision(request.supportsVision());
            }
            config.setUpdatedAt(Instant.now());
        }

        // Deactivate all, then activate the saved config
        repository.deactivateAllByUserId(user.getId());
        config.setActive(true);
        config = repository.save(config);

        log.info("api config saved, userId={} provider={} id={}", user.getId(), request.provider(), config.getId());
        UserApiConfigResponse response = toResponse(config);

        // Invalidate the Python cache asynchronously so the next chat request
        // uses the new key without waiting for TTL expiry.
        invalidatePythonCacheAsync(String.valueOf(user.getId()));

        return response;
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
     */
    @Transactional
    public UserApiConfigResponse activate(User user, UserApiConfigActivateRequest request) {
        UserApiConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("API config not found"));

        repository.deactivateAllByUserId(user.getId());
        config.setActive(true);
        config.setUpdatedAt(Instant.now());
        config = repository.save(config);

        log.info("api config activated, userId={} id={} provider={}", user.getId(), config.getId(), config.getProvider());
        return toResponse(config);
    }

    /**
     * Deactivates all configs for the user ("use platform default" mode).
     * Does not delete anything; the user can re-activate a config at any time.
     */
    @Transactional
    public void deactivateAll(User user) {
        repository.deactivateAllByUserId(user.getId());
        log.info("all api configs deactivated, userId={}", user.getId());
        invalidatePythonCacheAsync(String.valueOf(user.getId()));
    }

    @Transactional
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
                .map(c -> new UserApiConfigInternalResponse(
                        c.getProvider(),
                        encryptor.decrypt(c.getEncryptedApiKey()),   // plaintext for Python
                        c.getModel(),
                        c.getBaseUrl(),
                        c.isSupportsVision()
                ))
                .orElse(null);
    }

    /**
     * Flags the active config as needing an update.
     * Called by the Python agent when it receives an authentication error from the LLM provider.
     */
    @Transactional
    public void flagActiveAsNeedsUpdate(Long userId) {
        repository.flagActiveAsNeedsUpdate(userId);
        log.warn("api config flagged as needs_update, userId={}", userId);
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    /**
     * Asynchronously invalidates the Python agent's API config cache for the user.
     * Failures are logged but do not affect the save operation.
     */
    @Async
    public void invalidatePythonCacheAsync(String userId) {
        String token = tokenService.generateInternalServiceToken();
        try {
            agentRestClient.post()
                    .uri("/api/v1/apiconfig/cache/invalidate")
                    .header("Authorization", "Bearer " + token)
                    .header("X-User-Id", userId)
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
                ApiKeyEncryptor.mask(encryptor.decrypt(config.getEncryptedApiKey())),
                config.getModel(),
                config.getBaseUrl(),
                config.getDisplayName(),
                config.isActive(),
                config.isNeedsUpdate(),
                config.isSupportsVision(),
                config.getCreatedAt(),
                config.getUpdatedAt()
        );
    }
}
