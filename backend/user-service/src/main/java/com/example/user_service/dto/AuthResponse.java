package com.example.user_service.dto;

import java.time.Instant;

public record AuthResponse(
    String tokenType, String accessToken, Instant expiresAt, UserResponse user) {}
