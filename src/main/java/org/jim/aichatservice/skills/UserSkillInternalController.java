package org.jim.aichatservice.skills;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.skills.dto.UserSkillInternalListResponse;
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
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestHeader("X-User-Id") Long userId) {
        validateInternalToken(authorizationHeader);
        UserSkillInternalListResponse response = skillService.listEnabledByUserId(userId);
        log.info("Internal user skill list fetched, userId={} count={}", userId, response.skills().size());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    private void validateInternalToken(String authorizationHeader) {
        String token = authorizationHeader.startsWith("Bearer ")
                ? authorizationHeader.substring(7)
                : authorizationHeader;
        if (!tokenService.isInternalTokenValid(token)) {
            throw new UnauthorizedException("Invalid internal service token");
        }
    }
}
