package org.jim.aichatservice.user.dto;

public record UserResponse(
        Long id,
        String username,
        String email,
        String role
) {}
