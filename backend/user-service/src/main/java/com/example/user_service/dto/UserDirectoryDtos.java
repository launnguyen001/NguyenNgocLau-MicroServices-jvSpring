package com.example.user_service.dto;

import java.util.UUID;

public final class UserDirectoryDtos {
  private UserDirectoryDtos() {}

  public record User(UUID userId, String displayName, String avatarUrl) {}
  public record SellerRecipient(UUID userId, String displayName, String avatarUrl, String memberRole) {}
  public record SellerPickupAddress(UUID id, UUID sellerId, String contactName, String contactPhoneE164,
    String countryCode, String postalCode, String region, String city, String district, String ward,
    String addressLine1, String addressLine2) {}
}
