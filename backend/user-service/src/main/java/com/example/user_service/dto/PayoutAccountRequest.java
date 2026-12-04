package com.example.user_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PayoutAccountRequest(
    @NotBlank @Size(max = 32) String providerCode,
    @NotBlank @Size(max = 160) String accountHolderName,
    @NotBlank @Size(max = 200) String accountReference) {}
