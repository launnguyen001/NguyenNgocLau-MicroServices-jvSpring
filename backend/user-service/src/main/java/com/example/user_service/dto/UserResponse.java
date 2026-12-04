package com.example.user_service.dto;

import com.example.user_service.enums.AccountStatus;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(
    UUID id,
    String email,
    String phoneE164,
    AccountStatus accountStatus,
    String displayName,
    String avatarUrl,
    Instant createdAt,
    Instant updatedAt) {}
