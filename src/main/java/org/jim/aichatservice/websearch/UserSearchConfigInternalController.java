package org.jim.aichatservice.websearch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.websearch.dto.UserSearchConfigInternalResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Internal API for the Python ai-chat-agent service.
 *
 * <p>Bypasses Spring Security's user JWT filter.
 * Authentication is performed here using the shared INTERNAL_JWT_SECRET,
 * identical to the MCP, Skills, ApiConfig and Memory internal controllers.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/websearch/internal")
@RequiredArgsConstructor
public class UserSearchConfigInternalController {

    private final UserSearchConfigService searchConfigService;
    private final TokenService tokenService;

    /**
     * Get the active web search config with the DECRYPTED API key.
     * Returns null data when no active config exists (agent falls back to DuckDuckGo).
     */
    @PostMapping("/active")
    public ResponseEntity<ApiResponse<UserSearchConfigInternalResponse>> getActive(
            @RequestHeader("Authorization") String authorizationHeader) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        UserSearchConfigInternalResponse response = searchConfigService.getActiveForInternal(userId);
        log.info("internal web search config fetched, userId={} hasConfig={}", userId, response != null);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    // ── Token validation (same pattern as all other internal controllers) ────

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
