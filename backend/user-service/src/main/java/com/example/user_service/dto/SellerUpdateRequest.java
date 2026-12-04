package com.example.user_service.dto;

import com.example.user_service.enums.SellerAccountStatus;
import com.example.user_service.enums.SellerVerificationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SellerUpdateRequest(
    @NotBlank @Size(max = 160) String displayName,
    @Size(max = 200) String legalName,
    SellerAccountStatus accountStatus,
    SellerVerificationStatus verificationStatus) {}
