package com.example.user_service.dto;

import com.example.user_service.enums.SellerAddressType;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.UUID;

public record SellerAddressResponse(
  UUID id,
  UUID sellerId,
  SellerAddressType addressType,
  String contactName,
  String contactPhoneE164,
  String countryCode,
  String postalCode,
  String region,
  String city,
  String district,
  String ward,
  String addressLine1,
  String addressLine2,
  BigDecimal latitude,
  BigDecimal longitude,
  boolean defaultAddress,
  Instant createdAt,
  Instant updatedAt
) {}
