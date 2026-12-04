package com.example.user_service.dto;

import com.example.user_service.enums.SellerAccountStatus;
import com.example.user_service.enums.SellerVerificationStatus;
import java.time.Instant;
import java.util.UUID;

public record SellerResponse(
    UUID id,
    String slug,
    String displayName,
    String legalName,
    SellerAccountStatus accountStatus,
    SellerVerificationStatus verificationStatus,
    Instant createdAt,
    Instant updatedAt) {}
