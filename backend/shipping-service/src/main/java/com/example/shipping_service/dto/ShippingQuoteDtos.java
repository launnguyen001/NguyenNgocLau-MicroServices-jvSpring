package com.example.shipping_service.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class ShippingQuoteDtos {
  private ShippingQuoteDtos() {}
  public record Request(@NotBlank @Pattern(regexp="GHN|GHTK") String provider,
    @NotBlank String pickupProvince, String pickupDistrict, String pickupWard, String pickupAddress,
    @NotBlank String destinationProvince, String destinationDistrict, @NotBlank String destinationWard,
    @NotBlank String destinationAddress, @Positive int weightGrams, @PositiveOrZero long declaredValueVnd,
    @PositiveOrZero Integer lengthCm, @PositiveOrZero Integer widthCm, @PositiveOrZero Integer heightCm,
    Integer fromDistrictId, String fromWardCode, Integer toDistrictId, String toWardCode) {}
  public record Response(UUID id, String provider, long amount, String currency, boolean deliveryAvailable,
    String providerQuoteName, Instant expiresAt, Instant createdAt) {}
  public record Details(UUID id, String provider, long amount, String currency, boolean deliveryAvailable,
    Instant expiresAt, Request request) {}
}
