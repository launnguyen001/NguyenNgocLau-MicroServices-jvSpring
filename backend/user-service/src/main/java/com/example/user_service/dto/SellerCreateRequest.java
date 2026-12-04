package com.example.user_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record SellerCreateRequest(
    @NotBlank @Size(max = 100) String slug,
    @NotBlank @Size(max = 160) String displayName,
    @Size(max = 200) String legalName,
    @NotNull UUID ownerUserId) {}
