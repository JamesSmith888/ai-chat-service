package org.jim.aichatservice.apiconfig;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.apiconfig.dto.UserApiConfigInternalResponse;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader("X-User-Id") Long userId) {
        validateInternalToken(authorizationHeader);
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
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader("X-User-Id") Long userId) {
        validateInternalToken(authorizationHeader);
        apiConfigService.flagActiveAsNeedsUpdate(userId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    private void validateInternalToken(String authorizationHeader) {
        String token = authorizationHeader.startsWith("Bearer ")
                ? authorizationHeader.substring(7)
                : authorizationHeader;
        if (!tokenService.isInternalTokenValid(token)) {
            throw new UnauthorizedException("Invalid internal service token");
        }
    }
}
