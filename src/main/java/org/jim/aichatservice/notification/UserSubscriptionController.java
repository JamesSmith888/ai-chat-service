package org.jim.aichatservice.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.notification.dto.*;
import org.jim.aichatservice.user.User;
import org.jim.aichatservice.common.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

@Slf4j
@RestController
@RequestMapping("/api/v1/subscriptions")
@RequiredArgsConstructor
public class UserSubscriptionController {

    private final UserSubscriptionService subscriptionService;

    @PostMapping("/create")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> create(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid CreateSubscriptionRequest request) {
        SubscriptionResponse response = subscriptionService.create(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/list")
    public ResponseEntity<ApiResponse<SubscriptionListResponse>> list(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(ApiResponse.ok(subscriptionService.listByUser(user.getId())));
    }

    @PostMapping("/update")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> update(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UpdateSubscriptionRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(subscriptionService.update(user, request)));
    }

    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid DeleteSubscriptionRequest request) {
        subscriptionService.delete(user, request.id());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/toggle")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> toggle(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid ToggleSubscriptionRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                subscriptionService.toggle(user, request.id(), request.enabled())));
    }
}
