package org.jim.aichatservice.auth.dto;

public record ValidateResponse(
        Long userId,
        String username,
        String role
) {
}
