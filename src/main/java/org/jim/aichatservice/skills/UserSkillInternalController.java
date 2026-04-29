package org.jim.aichatservice.skills;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.skills.dto.SkillActivateRequest;
import org.jim.aichatservice.skills.dto.SkillFileContentResponse;
import org.jim.aichatservice.skills.dto.SkillFileInternalRequest;
import org.jim.aichatservice.skills.dto.UserSkillCreateRequest;
import org.jim.aichatservice.skills.dto.UserSkillInternalListResponse;
import org.jim.aichatservice.skills.dto.UserSkillInternalUpdateRequest;
import org.jim.aichatservice.skills.dto.UserSkillResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/skills/internal")
@RequiredArgsConstructor
public class UserSkillInternalController {

    private final UserSkillService skillService;
    private final TokenService tokenService;

    @PostMapping("/list")
    public ResponseEntity<ApiResponse<UserSkillInternalListResponse>> listEnabledSkills(
            @RequestHeader("Authorization") String authorizationHeader) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        UserSkillInternalListResponse response = skillService.listEnabledByUserId(userId);
        log.info("Internal user skill list fetched, userId={} count={}", userId, response.skills().size());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Fetch a single skill file's content for Tier-3 lazy loading by the Python agent.
     * Supports two lookup modes:
     * - By skillId + filename
     * - By userId + skillName + filename
     */
    @PostMapping("/file")
    public ResponseEntity<ApiResponse<SkillFileContentResponse>> getFileContent(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid SkillFileInternalRequest request) {
        Long tokenUserId = validateAndExtractUserId(authorizationHeader);
        validateFilename(request.filename());
        // When looking up by userId + skillName, verify the request userId matches
        // the caller's token uid to prevent one user from fetching another's skills.
        if (request.userId() != null && !request.userId().equals(tokenUserId)) {
            throw new UnauthorizedException("Token uid does not match request userId");
        }
        SkillFileContentResponse response;
        if (request.skillId() != null) {
            response = skillService.getFileContentInternal(request.skillId(), request.filename());
        } else if (request.userId() != null && request.skillName() != null) {
            response = skillService.getFileContentInternalByName(request.userId(), request.skillName(), request.filename());
        } else {
            throw new org.jim.aichatservice.common.exception.BadRequestException(
                    "Provide either skillId or (userId + skillName)");
        }
        log.debug("Internal skill file fetched, filename={}", request.filename());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Record a skill activation event.
     *
     * <p>Called by the Python agent as a fire-and-forget POST immediately
     * after {@code activate_skill} succeeds.  The call is authenticated via
     * the internal JWT so it does not require a user session.</p>
     */
    @PostMapping("/activate")
    public ResponseEntity<ApiResponse<Void>> recordActivation(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid SkillActivateRequest request) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        skillService.recordActivation(userId, request.skillName());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /**
     * Create a skill on behalf of the Python Agent.
     *
     * <p>Reuses the same {@link UserSkillCreateRequest} DTO and validation as
     * the public endpoint, but authenticates via internal JWT instead of user
     * session.  The User entity is resolved internally from the JWT uid claim.</p>
     */
    @PostMapping("/create")
    public ResponseEntity<ApiResponse<UserSkillResponse>> createSkill(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid UserSkillCreateRequest request) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        UserSkillResponse response = skillService.createInternal(userId, request);
        log.info("Internal skill created, userId={} name={}", userId, request.name());
        return ResponseEntity.status(201).body(ApiResponse.ok(response));
    }

    /**
     * Update a skill on behalf of the Python Agent (name-based lookup).
     *
     * <p>Uses {@link UserSkillInternalUpdateRequest} which identifies the skill
     * by {@code name} instead of UUID — the Agent only knows skills by name.
     * The service resolves the skill via {@code (userId, name)}.</p>
     */
    @PostMapping("/update")
    public ResponseEntity<ApiResponse<UserSkillResponse>> updateSkill(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid UserSkillInternalUpdateRequest request) {
        Long userId = validateAndExtractUserId(authorizationHeader);
        UserSkillResponse response = skillService.updateInternalByName(userId, request);
        log.info("Internal skill updated, userId={} name={}", userId, request.name());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Validate that a filename is a safe relative path with no traversal sequences.
     * Rejects null, empty, absolute paths, and directory traversal patterns.
     */
    private void validateFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new org.jim.aichatservice.common.exception.BadRequestException("Filename must not be empty");
        }
        // Reject path traversal sequences, absolute paths, and null bytes
        if (filename.contains("..") || filename.startsWith("/") || filename.startsWith("\\")
                || filename.contains("\0")) {
            throw new org.jim.aichatservice.common.exception.BadRequestException(
                    "Invalid filename: path traversal is not allowed");
        }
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

