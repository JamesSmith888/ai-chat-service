package org.jim.aichatservice.auth;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.dto.*;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.user.User;
import org.jim.aichatservice.user.UserRepository;
import org.jim.aichatservice.user.dto.UserResponse;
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
        user = userRepository.save(user);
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
        RefreshToken stored = refreshTokenRepository.findByToken(request.refreshToken())
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        if (stored.isRevoked() || stored.isExpired()) {
            log.warn("Refresh token rejected, revoked={} expired={}", stored.isRevoked(), stored.isExpired());
            throw new UnauthorizedException("Refresh token is expired or revoked");
        }

        // Refresh Token Rotation: mark only the presented token as consumed.
        // This preserves all other active sessions (other devices) while
        // preventing replay of this specific token.
        stored.markRevoked();
        // JPA will flush the dirty-state update on commit; the explicit save
        // makes the intent visible and ensures consistency within this TX.
        refreshTokenRepository.save(stored);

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
