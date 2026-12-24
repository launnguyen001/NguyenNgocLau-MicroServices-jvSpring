package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class InventoryReservationDtos {

  private InventoryReservationDtos() {}

  public record CreateRequest(
    @NotNull UUID inventoryId,
    @NotNull UUID orderId,
    @Positive long quantity,
    @NotBlank @Size(max = 160) String idempotencyKey,
    String sourceOrder,
    UUID flashSaleLineId
  ) {
    public String effectiveSourceOrder() {
      return sourceOrder == null || sourceOrder.isBlank() ? "NORMAL" : sourceOrder.trim();
    }
  }

  public record Response(
    UUID id,
    UUID inventoryId,
    UUID orderId,
    long quantity,
    String idempotencyKey,
    String sourceOrder,
    UUID flashSaleLineId,
    String reservationStatus,
    Instant committedAt,
    Instant releasedAt,
    Instant createdAt,
    Instant updatedAt
  ) {}
}
