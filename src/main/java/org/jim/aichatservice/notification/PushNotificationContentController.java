package org.jim.aichatservice.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.notification.dto.MarkReadRequest;
import org.jim.aichatservice.notification.dto.NotificationContentResponse;
import org.jim.aichatservice.notification.dto.NotificationInboxResponse;
import org.jim.aichatservice.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

@Slf4j
@RestController
@RequestMapping("/api/v1/notification/inbox")
@RequiredArgsConstructor
public class PushNotificationContentController {

    private final PushNotificationContentService service;

    /** Paginated inbox list; client passes {"page": 0} for first page. */
    @PostMapping("/list")
    public ResponseEntity<ApiResponse<NotificationInboxResponse>> list(
            @AuthenticationPrincipal User user,
            @RequestBody(required = false) PageRequest pageRequest) {
        int page = pageRequest != null && pageRequest.page() != null ? pageRequest.page() : 0;
        return ResponseEntity.ok(ApiResponse.ok(service.listInbox(user.getId(), page)));
    }

    @PostMapping("/detail")
    public ResponseEntity<ApiResponse<NotificationContentResponse>> detail(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid MarkReadRequest request) {
        Long id = Long.parseLong(request.id());
        NotificationContentResponse detail = service.getDetail(user.getId(), id);
        // Mark as read on open
        service.markRead(user.getId(), id);
        return ResponseEntity.ok(ApiResponse.ok(detail));
    }

    @PostMapping("/read")
    public ResponseEntity<ApiResponse<Void>> read(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid MarkReadRequest request) {
        service.markRead(user.getId(), Long.parseLong(request.id()));
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/read-all")
    public ResponseEntity<ApiResponse<Void>> readAll(@AuthenticationPrincipal User user) {
        service.markAllRead(user.getId());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /** Simple container for optional page parameter. */
    record PageRequest(Integer page) {}
}
