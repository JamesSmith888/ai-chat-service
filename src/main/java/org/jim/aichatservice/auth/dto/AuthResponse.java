package org.jim.aichatservice.auth.dto;

import org.jim.aichatservice.user.dto.UserResponse;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        UserResponse user
) {}
