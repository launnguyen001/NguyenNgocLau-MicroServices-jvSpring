package com.example.user_service.dto;

import com.example.user_service.enums.AccountStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserUpdateRequest(
    @Email @Size(max = 320) String email,
    @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$") String phoneE164,
    AccountStatus accountStatus) {}
