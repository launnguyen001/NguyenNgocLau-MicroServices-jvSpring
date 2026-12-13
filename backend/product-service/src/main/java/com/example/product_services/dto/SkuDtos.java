package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class SkuDtos {

  private SkuDtos() {}

  public record CreateRequest(
    @NotNull UUID listingId,
    @NotBlank @Size(max = 100) String sellerSku,
    @NotNull @DecimalMin("0.0000") @Digits(
      integer = 15,
      fraction = 4
    ) BigDecimal price,
    @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
    UUID warehouseAddressId
  ) {}

  public record UpdateRequest(
    @NotBlank @Size(max = 100) String sellerSku,
    @NotNull @DecimalMin("0.0000") @Digits(
      integer = 15,
      fraction = 4
    ) BigDecimal price,
    @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
    @NotBlank @Pattern(regexp = "ACTIVE|INACTIVE") String skuStatus
  ) {}

  public record WarehouseRequest(@NotNull UUID warehouseAddressId) {}

  public record Response(
    UUID id,
    UUID listingId,
    String sellerSku,
    BigDecimal price,
    String currency,
    String skuStatus,
    UUID warehouseAddressId,
    Instant createdAt,
    Instant updatedAt
  ) {}
}
