package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class InventoryDtos {

  private InventoryDtos() {}

  public record CreateRequest(
    @NotNull UUID skuId,
    @Min(0) Long initialOnHand,
    @Size(max = 500) String reason
  ) {}

  public record AdjustmentRequest(
    @NotNull Long onHandDelta,
    @NotBlank @Size(max = 500) String reason,
    @NotBlank @Size(max = 160) String idempotencyKey
  ) {}

  public record Response(
    UUID id,
    UUID skuId,
    long onHandQuantity,
    long allocatedQuantity,
    long reservedQuantity,
    long availableQuantity,
    long version,
    Instant createdAt,
    Instant updatedAt
  ) {}

  public record MovementResponse(
    UUID id,
    UUID inventoryId,
    String movementType,
    long onHandDelta,
    long allocatedDelta,
    long reservedDelta,
    String referenceType,
    UUID referenceId,
    UUID flashSaleLineId,
    UUID campaignId,
    String reason,
    String idempotencyKey,
    Instant createdAt
  ) {}
}
