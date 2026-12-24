package com.example.product_services.flash_sale.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class FlashSaleDtos {

  private FlashSaleDtos() {}

  public record CreateCampaignRequest(
    @NotBlank @Size(max = 200) String name,
    @NotNull Instant registrationStartAt,
    @NotNull Instant registrationEndAt,
    @NotNull Instant saleStartAt,
    @NotNull Instant saleEndAt
  ) {}

  public record CampaignResponse(
    UUID id,
    String name,
    String status,
    Instant registrationStartAt,
    Instant registrationEndAt,
    Instant saleStartAt,
    Instant saleEndAt,
    Instant closedAt,
    Instant createdAt,
    Instant updatedAt
  ) {}

  public record RegisterLineRequest(
    @NotNull UUID skuId,
    @Positive long registeredQuantity,
    @NotNull @DecimalMin("0.0001") BigDecimal salePrice,
    @Pattern(regexp = "^[A-Z]{3}$") String currency
  ) {}

  public record LineResponse(
    UUID id,
    UUID flashSaleId,
    String campaignStatus,
    UUID sellerId,
    UUID skuId,
    UUID inventoryId,
    long registeredQuantity,
    BigDecimal salePrice,
    String currency,
    String status,
    long allocatedQuantity,
    Instant approvedAt,
    Instant createdAt
  ) {}

  public record LineValidationRequest(
    @NotNull UUID lineId,
    @NotNull UUID skuId,
    @NotNull UUID sellerId,
    @Positive long quantity
  ) {}

  public record LineValidationResponse(
    UUID campaignId,
    UUID lineId,
    UUID inventoryId,
    UUID skuId,
    UUID sellerId,
    BigDecimal salePrice,
    String currency,
    long availableQuantity,
    boolean active
  ) {}
}
