package com.example.user_service.dto;

import com.example.user_service.enums.SellerAccountStatus;
import com.example.user_service.enums.SellerVerificationStatus;
import java.time.Instant;
import java.util.UUID;

/** Storefront-safe seller fields; legal and internal account data stay private. */
public record SellerPublicResponse(
  UUID id,
  String slug,
  String displayName,
  SellerAccountStatus accountStatus,
  SellerVerificationStatus verificationStatus,
  Instant createdAt
) {
  public static SellerPublicResponse from(SellerResponse seller) {
    return new SellerPublicResponse(
      seller.id(), seller.slug(), seller.displayName(),
      seller.accountStatus(), seller.verificationStatus(), seller.createdAt()
    );
  }
}
