package org.jim.aichatservice.conversation;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.conversation.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/conversations")
@RequiredArgsConstructor
public class ConversationController {

    private final ConversationService conversationService;

    @PostMapping("/sync")
    public ResponseEntity<ApiResponse<ConversationResponse>> sync(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid ConversationSyncRequest request) {
        ConversationResponse response = conversationService.sync(user.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<ConversationSearchResponse>> search(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid ConversationSearchRequest request) {
        ConversationSearchResponse response = conversationService.search(user.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/list")
    public ResponseEntity<ApiResponse<ConversationListResponse>> list(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid ConversationListRequest request) {
        ConversationListResponse response = conversationService.list(user.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/by-thread-id")
    public ResponseEntity<ApiResponse<ConversationResponse>> byThreadId(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid ConversationThreadRequest request) {
        ConversationResponse response = conversationService.byThreadId(user.getId(), request).orElse(null);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<ConversationOperationResponse>> delete(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid ConversationDeleteRequest request) {
        ConversationOperationResponse response = conversationService.delete(user.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}