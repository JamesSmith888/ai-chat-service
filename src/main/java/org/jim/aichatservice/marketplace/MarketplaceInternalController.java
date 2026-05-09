package org.jim.aichatservice.marketplace;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.marketplace.dto.MarketplaceInstallRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/v1/marketplace/internal")
@RequiredArgsConstructor
public class MarketplaceInternalController {

    private final MarketplaceService marketplaceService;
    private final TokenService tokenService;

    /**
     * Install a marketplace item on behalf of the Python Agent.
     *
     * <p>Uses the same MarketplaceService.install semantics as the public
     * endpoint so install records, counters, duplicate-name errors, and SKILL
     * vs MCP domain writes remain consistent with the Flutter marketplace UI.</p>
     */
    @PostMapping("/install")
    public ResponseEntity<ApiResponse<Void>> install(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid MarketplaceInstallRequest request) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        marketplaceService.installInternal(userId, request);
        log.info("Internal marketplace item installed, userId={} itemId={}", userId, request.itemId());
        return ResponseEntity.ok(ApiResponse.ok(null));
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