package com.example.user_service.dto;

import java.time.Instant;
import java.util.UUID;

public record UserAddressResponse(
    UUID id,
    UUID userId,
    String label,
    String recipientName,
    String recipientPhoneE164,
    String countryCode,
    String postalCode,
    String region,
    String city,
    String district,
    String ward,
    String addressLine1,
    String addressLine2,
    boolean defaultShipping,
    boolean defaultBilling,
    Instant createdAt,
    Instant updatedAt) {}
