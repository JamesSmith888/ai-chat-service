package org.jim.aichatservice.preference;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.preference.dto.PreferenceGetRequest;
import org.jim.aichatservice.preference.dto.PreferenceResponse;
import org.jim.aichatservice.preference.dto.PreferenceSetRequest;
import org.jim.aichatservice.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * User-facing CRUD for the preference store.
 *
 * <p>Conforms to constraint #2 in {@code ai-chat-service/AGENTS.md}:
 * POST-only, request bodies as records, responses wrapped in
 * {@link ApiResponse}.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/preferences")
@RequiredArgsConstructor
public class UserPreferenceController {

    private final UserPreferenceService preferenceService;

    /** Read a single preference value (or {@code null} if unset). */
    @PostMapping("/get")
    public ResponseEntity<ApiResponse<PreferenceResponse>> get(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid PreferenceGetRequest request) {
        String value = preferenceService.getPreference(user.getId(), request.key());
        return ResponseEntity.ok(ApiResponse.ok(new PreferenceResponse(request.key(), value)));
    }

    /**
     * UPSERT a preference value.  Returns the canonical (lowercased)
     * value that was persisted.  Returns HTTP 400 if the key is unknown
     * or the value is not in the per-key whitelist.
     */
    @PostMapping("/set")
    public ResponseEntity<ApiResponse<PreferenceResponse>> set(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid PreferenceSetRequest request) {
        String canonicalValue = preferenceService.setPreference(
                user.getId(), request.key(), request.value());
        return ResponseEntity.ok(ApiResponse.ok(
                new PreferenceResponse(request.key(), canonicalValue)));
    }

    /**
     * Delete a preference.  Idempotent — returns the same payload whether
     * the key existed or not.
     */
    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<PreferenceResponse>> delete(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid PreferenceGetRequest request) {
        preferenceService.deletePreference(user.getId(), request.key());
        return ResponseEntity.ok(ApiResponse.ok(new PreferenceResponse(request.key(), null)));
    }
}
