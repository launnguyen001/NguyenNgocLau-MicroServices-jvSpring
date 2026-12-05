package com.example.user_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserProfileRequest(
  @NotBlank @Size(max = 120) String displayName,
  String avatarUrl
) {}
