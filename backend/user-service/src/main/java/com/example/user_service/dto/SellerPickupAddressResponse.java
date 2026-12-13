package com.example.user_service.dto;

import com.example.user_service.enums.SellerAddressType;
import java.util.UUID;

public record SellerPickupAddressResponse(
  UUID id, UUID sellerId, SellerAddressType addressType, String countryCode,
  String postalCode, String region, String city, String district, String ward,
  String addressLine1, String addressLine2
) {}
