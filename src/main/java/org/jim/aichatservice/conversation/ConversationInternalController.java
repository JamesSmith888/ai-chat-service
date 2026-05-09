package org.jim.aichatservice.conversation;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.conversation.dto.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/conversations/internal")
@RequiredArgsConstructor
public class ConversationInternalController {

    private final ConversationService conversationService;
    private final TokenService tokenService;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<ConversationSearchResponse>> search(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody @Valid ConversationSearchRequest request) {
        Long userId = validateAndExtractUserId(authHeader);
        ConversationSearchResponse response = conversationService.search(userId, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/by-thread-id")
    public ResponseEntity<ApiResponse<ConversationResponse>> byThreadId(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody @Valid ConversationThreadRequest request) {
        Long userId = validateAndExtractUserId(authHeader);
        ConversationResponse response = conversationService.byThreadId(userId, request).orElse(null);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    private Long validateAndExtractUserId(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            throw new UnauthorizedException("Missing Authorization header");
        }
        String token = authHeader.startsWith("Bearer ")
                ? authHeader.substring(7)
                : authHeader;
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