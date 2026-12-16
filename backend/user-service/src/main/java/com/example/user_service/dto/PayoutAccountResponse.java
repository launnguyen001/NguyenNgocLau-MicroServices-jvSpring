package com.example.user_service.dto;

import com.example.user_service.enums.PayoutVerificationStatus;
import java.time.Instant;
import java.util.UUID;

public record PayoutAccountResponse(
  UUID id,
  UUID sellerId,
  String providerCode,
  String accountHolderName,
  String accountReferenceLast4,
  PayoutVerificationStatus verificationStatus,
  String verificationNote,
  Instant reviewedAt,
  UUID reviewedBy,
  boolean defaultAccount,
  Instant createdAt,
  Instant updatedAt
) {}
