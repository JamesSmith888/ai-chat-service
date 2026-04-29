package org.jim.aichatservice.preference;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.preference.dto.PreferenceGetRequest;
import org.jim.aichatservice.preference.dto.PreferenceResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal API consumed by the Python ai-chat-agent service.
 *
 * <p>Authentication uses the shared {@code INTERNAL_JWT_SECRET} validated
 * inside the controller (constraint #5 in {@code ai-chat-service/AGENTS.md}).
 * The {@code uid} claim of the internal JWT identifies the end-user whose
 * preference is being read — never trust an {@code X-User-Id} header
 * (OWASP A01).
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/preferences/internal")
@RequiredArgsConstructor
public class UserPreferenceInternalController {

    private final UserPreferenceService preferenceService;
    private final TokenService tokenService;

    /**
     * Read a single preference for the user identified by the internal JWT.
     * Returns HTTP 200 with {@code value=null} when the preference is unset
     * — the agent treats {@code null} as "use the platform default".
     */
    @PostMapping("/get")
    public ResponseEntity<ApiResponse<PreferenceResponse>> get(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid PreferenceGetRequest request) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        String value = preferenceService.getPreference(userId, request.key());
        log.debug("internal preference fetched, userId={} key={} hasValue={}",
                userId, request.key(), value != null);
        return ResponseEntity.ok(ApiResponse.ok(new PreferenceResponse(request.key(), value)));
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
