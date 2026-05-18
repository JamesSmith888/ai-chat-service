package org.jim.aichatservice.systemsettings;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.systemsettings.dto.SystemSettingResponse;
import org.jim.aichatservice.systemsettings.dto.SystemSettingUpdateRequest;
import org.jim.aichatservice.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Admin-only endpoints for managing global system settings.
 *
 * <p>Protected by {@code .hasRole("ADMIN")} in {@code SecurityConfig}.
 * Conforms to constraint #2 (POST-only, {@link ApiResponse} wrappers).
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/system-settings/admin")
@RequiredArgsConstructor
public class SystemSettingAdminController {

    private final SystemSettingService service;

    /**
     * List all system settings.  The Flutter admin UI uses this to
     * populate the settings management page.
     */
    @PostMapping("/list")
    public ResponseEntity<ApiResponse<List<SystemSettingResponse>>> listAll(
            @AuthenticationPrincipal User user) {
        log.debug("admin list system settings, userId={}", user.getId());
        List<SystemSettingResponse> items = service.listAll().stream()
                .map(SystemSettingAdminController::toResponse)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(items));
    }

    /**
     * Update a single system setting value.  Validates type/range.
     */
    @PostMapping("/update")
    public ResponseEntity<ApiResponse<SystemSettingResponse>> update(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid SystemSettingUpdateRequest request) {
        SystemSetting updated = service.updateSetting(
                request.key(), request.value(), user.getId());
        return ResponseEntity.ok(ApiResponse.ok(toResponse(updated)));
    }

    private static SystemSettingResponse toResponse(SystemSetting s) {
        return new SystemSettingResponse(
                s.getSettingKey(),
                s.getSettingValue(),
                s.getCategory(),
                s.getValueType(),
                s.getDescription());
    }
}
