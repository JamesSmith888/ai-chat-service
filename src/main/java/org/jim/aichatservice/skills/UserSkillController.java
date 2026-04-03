package org.jim.aichatservice.skills;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.skills.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/skills")
@RequiredArgsConstructor
public class UserSkillController {

    private final UserSkillService skillService;

    @PostMapping("/create")
    public ResponseEntity<ApiResponse<UserSkillResponse>> create(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserSkillCreateRequest request) {
        UserSkillResponse response = skillService.create(user, request);
        return ResponseEntity.status(201).body(ApiResponse.ok(response));
    }

    @PostMapping("/list")
    public ResponseEntity<ApiResponse<UserSkillListResponse>> list(
            @AuthenticationPrincipal User user) {
        UserSkillListResponse response = skillService.listByUser(user);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/update")
    public ResponseEntity<ApiResponse<UserSkillResponse>> update(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserSkillUpdateRequest request) {
        UserSkillResponse response = skillService.update(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserSkillDeleteRequest request) {
        skillService.delete(user, request);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/toggle")
    public ResponseEntity<ApiResponse<UserSkillResponse>> toggle(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserSkillToggleRequest request) {
        UserSkillResponse response = skillService.toggle(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Fetch the full content of a single bundled skill file (Tier-3 lazy load).
     * Content is not included in the list response to keep payloads small.
     */
    @PostMapping("/file/content")
    public ResponseEntity<ApiResponse<SkillFileContentResponse>> getFileContent(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid SkillFileContentRequest request) {
        SkillFileContentResponse response = skillService.getFileContent(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}

