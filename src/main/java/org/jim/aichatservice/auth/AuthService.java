package org.jim.aichatservice.auth;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.dto.*;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.user.User;
import org.jim.aichatservice.user.UserRepository;
import org.jim.aichatservice.user.dto.UserResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    @Transactional(timeout = 30)
    public AuthResponse register(RegisterRequest request) {
        // Cheap pre-check (fast-path UX): surfaces a friendly message in the
        // common single-request case without taking a DB write round-trip.
        // Concurrent same-username/email registrations may both pass this
        // gate, so the DB unique constraint below is the SOURCE OF TRUTH.
        if (userRepository.existsByUsername(request.username())) {
            throw new BadRequestException("Username already taken");
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new BadRequestException("Email already registered");
        }

        User user = User.builder()
                .username(request.username())
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))
                .build();
        try {
            user = userRepository.save(user);
        } catch (DataIntegrityViolationException ex) {
            // TOCTOU race: a parallel registration won the unique-constraint
            // race between our exists*() pre-check and this insert.  Surface
            // the same human-readable 400 the pre-check would have returned
            // instead of leaking a generic 500 + stack trace through
            // GlobalExceptionHandler.
            String detail = (ex.getMostSpecificCause() != null
                    ? ex.getMostSpecificCause().getMessage()
                    : ex.getMessage());
            String lower = detail == null ? "" : detail.toLowerCase();
            String userMessage;
            if (lower.contains("email")) {
                userMessage = "Email already registered";
            } else if (lower.contains("username")) {
                userMessage = "Username already taken";
            } else {
                // Fallback when the driver does not name the offending column
                // (some PostgreSQL drivers omit it under READ COMMITTED races).
                userMessage = "Username or email already taken";
            }
            log.warn("Register lost unique-constraint race, mapped to 400, detail={}", detail);
            throw new BadRequestException(userMessage);
        }
        log.info("User registered, userId={} username={}", user.getId(), user.getUsername());

        return buildAuthResponse(user);
    }

    @Transactional(timeout = 30)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            log.warn("Login failed, invalid password, username={}", request.username());
            throw new UnauthorizedException("Invalid credentials");
        }

        // Do NOT revoke existing sessions — users may be logged in on multiple
        // devices simultaneously.  Each session holds its own refresh token
        // (180-day sliding window) and is invalidated only by a password change
        // or explicit logout from that device.
        log.info("User logged in, userId={} username={}", user.getId(), user.getUsername());

        return buildAuthResponse(user);
    }

    @Transactional(timeout = 30)
    public AuthResponse refresh(RefreshRequest request) {
        // Fetch first so we can return a precise error code AND surface the
        // owning user for token-rotation logging.  This SELECT is read-only
        // — the actual consume step below is the row-level atomic guard.
        RefreshToken stored = refreshTokenRepository.findByToken(request.refreshToken())
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        // Cheap pre-check: avoid a doomed UPDATE round-trip when the token is
        // already known-bad.  The atomic UPDATE below is still the source of
        // truth for concurrent-consumer rejection.
        if (stored.isExpired()) {
            log.warn("Refresh token rejected, reason=expired userId={}",
                    stored.getUser().getId());
            throw new UnauthorizedException("Refresh token is expired or revoked");
        }

        // Refresh Token Rotation, atomic consume (RFC 6819 §5.2.2.3).
        //
        // The previous implementation read the row, checked ``isRevoked()``
        // in application code, then ``markRevoked() + save()``.  Two
        // concurrent ``/auth/refresh`` calls with the same token both passed
        // the check and BOTH issued a fresh access+refresh pair, defeating
        // rotation guarantees and any reuse-detection downstream.
        //
        // ``consumeIfActive`` performs a single atomic
        // ``UPDATE ... WHERE token = ? AND revoked = false`` and returns the
        // affected row count.  Exactly one of N concurrent callers observes
        // ``rows == 1``; all others see ``rows == 0`` and are rejected with
        // the same 401 a stolen-and-replayed token would receive.
        int consumed = refreshTokenRepository.consumeIfActive(request.refreshToken());
        if (consumed != 1) {
            log.warn("Refresh token rejected, reason=already-consumed userId={} consumed={}",
                    stored.getUser().getId(), consumed);
            throw new UnauthorizedException("Refresh token is expired or revoked");
        }

        log.info("Token refreshed, userId={}", stored.getUser().getId());
        return buildAuthResponse(stored.getUser());
    }

    private AuthResponse buildAuthResponse(User user) {
        String accessToken = tokenService.generateAccessToken(user);
        String rawRefresh = tokenService.generateRefreshTokenValue();

        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .token(rawRefresh)
                .expiresAt(tokenService.refreshTokenExpiry())
                .build();
        refreshTokenRepository.save(refreshToken);

        UserResponse userResponse = new UserResponse(
                user.getId(), user.getUsername(), user.getEmail(), user.getRole().name());

        return new AuthResponse(accessToken, rawRefresh, userResponse);
    }

    public ValidateResponse validate(String accessToken) {
        if (!tokenService.isAccessTokenValid(accessToken)) {
            throw new UnauthorizedException("Invalid or expired token");
        }
        String username = tokenService.extractUsername(accessToken);
        Long userId = tokenService.extractUserId(accessToken);
        String role = tokenService.extractRole(accessToken);
        log.info("Token validated, userId={} username={}", userId, username);
        return new ValidateResponse(userId, username, role);
    }

    @Transactional(timeout = 30)
    public void changePassword(User user, ChangePasswordRequest request) {
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            log.warn("Change password failed, invalid current password, userId={}", user.getId());
            throw new UnauthorizedException("Current password is incorrect");
        }
        userRepository.updatePassword(
                user.getId(),
                passwordEncoder.encode(request.newPassword()),
                Instant.now());
        // Revoke all refresh tokens so other sessions must re-authenticate.
        refreshTokenRepository.revokeAllByUserId(user.getId());
        log.info("Password changed, userId={}", user.getId());
    }

    @Transactional(timeout = 30)
    public void deleteAccount(User user, String password) {
        if (!passwordEncoder.matches(password, user.getPassword())) {
            log.warn("Delete account failed, invalid password, userId={}", user.getId());
            throw new UnauthorizedException("Invalid password");
        }
        // All related rows (refresh_tokens, mcp_server_configs, user_skills,
        // user_api_configs) are removed automatically via ON DELETE CASCADE.
        userRepository.delete(user);
        log.info("Account deleted, userId={} username={}", user.getId(), user.getUsername());
    }
}
