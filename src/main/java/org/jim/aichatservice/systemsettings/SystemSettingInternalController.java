package org.jim.aichatservice.systemsettings;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.systemsettings.dto.SystemSettingResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Internal endpoint consumed by the Python ai-chat-agent service.
 *
 * <p>Returns all system settings as a flat key→value map for efficient
 * overlay onto the Python {@code Settings} dataclass.  Authentication
 * uses the shared {@code INTERNAL_JWT_SECRET} (constraint #5).
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/system-settings/internal")
@RequiredArgsConstructor
public class SystemSettingInternalController {

    private final SystemSettingService service;
    private final TokenService tokenService;

    /**
     * Bulk-read all system settings.  The Python agent calls this at
     * startup and periodically (every ~5 min) to pick up admin changes
     * without restart.
     *
     * <p>Returns {@code Map<String, String>} (key→value) rather than
     * the full DTO to minimise wire size and parsing overhead.
     */
    @PostMapping("/list")
    public ResponseEntity<ApiResponse<List<SystemSettingResponse>>> list(
            @RequestHeader("Authorization") String authorizationHeader) {
        validateServiceToken(authorizationHeader);
        List<SystemSettingResponse> items = service.listAll().stream()
                .map(s -> new SystemSettingResponse(
                        s.getSettingKey(),
                        s.getSettingValue(),
                        s.getCategory(),
                        s.getValueType(),
                        s.getDescription()))
                .toList();
        log.debug("internal system settings list, count={}", items.size());
        return ResponseEntity.ok(ApiResponse.ok(items));
    }

    private void validateServiceToken(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            throw new UnauthorizedException("Missing Authorization header");
        }
        String token = authorizationHeader.startsWith("Bearer ")
                ? authorizationHeader.substring(7)
                : authorizationHeader;
        if (!tokenService.isInternalTokenValid(token)) {
            throw new UnauthorizedException("Invalid internal service token");
        }
    }
}
