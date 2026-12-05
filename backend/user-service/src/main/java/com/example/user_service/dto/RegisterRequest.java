package com.example.user_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
    @Email @NotBlank @Size(max = 320) String email,
    @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$", message = "Phone must use E.164 format")
        String phoneE164,
    @NotBlank @Size(max = 120) String displayName,
    @NotBlank @Size(min = 8, max = 72) String password) {}
