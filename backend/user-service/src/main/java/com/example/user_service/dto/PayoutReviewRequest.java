package com.example.user_service.dto;

import com.example.user_service.enums.PayoutVerificationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PayoutReviewRequest(
  @NotNull PayoutVerificationStatus verificationStatus,
  @Size(max = 1000) String note
) {}
