package org.jim.aichatservice.mcp;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.mcp.dto.McpServerInternalListResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/mcp/internal")
@RequiredArgsConstructor
public class McpServerInternalController {

    private final McpServerConfigService mcpService;
    private final TokenService tokenService;

    @PostMapping("/servers/list")
    public ResponseEntity<ApiResponse<McpServerInternalListResponse>> listEnabledServers(
            @RequestHeader("Authorization") String authorizationHeader) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        McpServerInternalListResponse response = mcpService.listEnabledByUserId(userId);
        log.info("Internal MCP server list fetched, userId={} count={}", userId, response.servers().size());
        return ResponseEntity.ok(ApiResponse.ok(response));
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
