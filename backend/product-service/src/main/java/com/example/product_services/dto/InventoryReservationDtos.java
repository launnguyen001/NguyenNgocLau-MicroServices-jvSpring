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
    @NotNull @Future Instant expiresAt
  ) {}

  public record Response(
    UUID id,
    UUID inventoryId,
    UUID orderId,
    long quantity,
    String idempotencyKey,
    String reservationStatus,
    Instant expiresAt,
    Instant committedAt,
    Instant releasedAt,
    Instant createdAt,
    Instant updatedAt
  ) {}
}
