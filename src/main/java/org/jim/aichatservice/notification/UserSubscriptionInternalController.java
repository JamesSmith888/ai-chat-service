package org.jim.aichatservice.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.notification.dto.InternalCreateSubscriptionRequest;
import org.jim.aichatservice.notification.dto.SubscriptionResponse;
import org.jim.aichatservice.notification.dto.UpdateSubscriptionRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

/**
 * Internal endpoint called by the Python AI agent's {@code create_subscription} tool.
 * Validated with the shared INTERNAL_JWT_SECRET (not the user JWT).
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/subscriptions/internal")
@RequiredArgsConstructor
public class UserSubscriptionInternalController {

    private final UserSubscriptionService subscriptionService;
    private final TokenService tokenService;

    @PostMapping("/create")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> create(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid InternalCreateSubscriptionRequest request) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        SubscriptionResponse response = subscriptionService.createInternal(userId, request);
        log.info("subscription created via internal API, userId={} name={}", userId, request.name());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/update")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> update(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid UpdateSubscriptionRequest request) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        SubscriptionResponse response = subscriptionService.updateInternal(userId, request);
        log.info("subscription updated via internal API, userId={} id={}", userId, request.id());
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
