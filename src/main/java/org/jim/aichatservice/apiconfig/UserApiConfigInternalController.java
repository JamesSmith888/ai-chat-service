package org.jim.aichatservice.apiconfig;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.apiconfig.dto.UserApiConfigByIdRequest;
import org.jim.aichatservice.apiconfig.dto.UserApiConfigInternalResponse;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

/**
 * Internal API for the Python ai-chat-agent service.
 *
 * All endpoints here bypass Spring Security's user JWT filter.
 * Authentication is performed inside this controller using the shared
 * INTERNAL_JWT_SECRET — identical to the MCP and Skills internal controllers.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/apiconfig/internal")
@RequiredArgsConstructor
public class UserApiConfigInternalController {

    private final UserApiConfigService apiConfigService;
    private final TokenService tokenService;

    /**
     * Get the active API config for a user with the DECRYPTED API key.
     * Returns null (empty data) if no active config exists.
     */
    @PostMapping("/active")
    public ResponseEntity<ApiResponse<UserApiConfigInternalResponse>> getActive(
            @RequestHeader("Authorization") String authorizationHeader) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        UserApiConfigInternalResponse response = apiConfigService.getActiveForInternal(userId);
        log.info("internal api config fetched, userId={} hasConfig={}", userId, response != null);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Flag the active API config as "needs update" when the LLM provider
     * rejects the key with an authentication error.
     * The user will see an alert in the settings page on next open.
     */
    @PostMapping("/flag-needs-update")
    public ResponseEntity<ApiResponse<Void>> flagNeedsUpdate(
            @RequestHeader("Authorization") String authorizationHeader) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        apiConfigService.flagActiveAsNeedsUpdate(userId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /**
     * Get a specific API config by ID with the DECRYPTED API key.
     *
     * <p>Used by the Python agent when the Flutter client sends a {@code config_id}
     * in the chat request body to override the active key for that conversation
     * without changing the global active flag.
     *
     * <p>Returns HTTP 404 when the config does not exist or does not belong to
     * the user (prevents cross-user data leakage).
     */
    @PostMapping("/by-id")
    public ResponseEntity<ApiResponse<UserApiConfigInternalResponse>> getById(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid UserApiConfigByIdRequest request) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        UserApiConfigInternalResponse response = apiConfigService.getByIdForInternal(userId, request.configId());
        if (response == null) {
            log.warn("internal api config by-id not found, userId={} configId={}", userId, request.configId());
            return ResponseEntity.status(404).body(ApiResponse.error("API config not found"));
        }
        log.info("internal api config by-id fetched, userId={} configId={}", userId, request.configId());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * List ALL API configs for a user with decrypted keys (active first).
     *
     * <p>Used by the Python agent to discover non-active configs that may serve
     * as image-generation backends (cross-provider image gen).
     */
    @PostMapping("/all")
    public ResponseEntity<ApiResponse<java.util.List<UserApiConfigInternalResponse>>> listAll(
            @RequestHeader("Authorization") String authorizationHeader) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        var configs = apiConfigService.listAllForInternal(userId);
        log.info("internal api config list-all, userId={} count={}", userId, configs.size());
        return ResponseEntity.ok(ApiResponse.ok(configs));
    }

    private Long validateAndExtractUserId(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            throw new UnauthorizedException("Missing Authorization header");
        }
        String token = authorizationHeader.startsWith("Bearer ")
                ? authorizationHeader.substring(7)
                : authorizationHeader;
        if (!tokenService.isInternalTokenValid(token)) {
            throw new UnauthorizedException("Invalid internal service token");
        }
        Long userId = tokenService.extractInternalUserId(token);
        if (userId == null) {
            throw new UnauthorizedException("Internal token missing required uid claim");
        }
        return userId;
    }
}
