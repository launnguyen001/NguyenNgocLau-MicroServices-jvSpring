package com.example.order_service.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CartDtos {
  private CartDtos() {}

  public record AddItemRequest(@NotNull UUID skuId, @Min(1) @Max(99) long quantity,
      UUID flashSaleLineId) {
    public AddItemRequest(UUID skuId, long quantity) { this(skuId, quantity, null); }
  }

  public record UpdateItemRequest(@Min(1) @Max(99) long quantity) {}

  public record Item(
    UUID id,
    UUID skuId,
    UUID flashSaleLineId,
    boolean flashSaleActive,
    Long availableQuantity,
    UUID listingId,
    UUID productId,
    UUID sellerId,
    String productName,
    String listingTitle,
    String skuLabel,
    BigDecimal price,
    String currency,
    long quantity,
    UUID warehouseAddressId,
    Instant addedAt,
    Instant updatedAt
  ) {}

  public record Cart(
    List<Item> items,
    String currency,
    BigDecimal subtotal,
    int itemCount,
    long totalQuantity
  ) {}
}
