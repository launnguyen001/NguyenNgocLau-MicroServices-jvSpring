package com.example.order_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CheckoutDtos {
  private CheckoutDtos() {}

  public record CreateRequest(
      @NotNull UUID addressId,
      @NotEmpty @Size(max = 50) List<@Valid LineRequest> items,
      @NotEmpty List<@Valid SellerShippingQuote> sellerShippingQuotes) {}

  /** flashSaleLineId identifies a Flash Sale line; when absent the line is a normal-sale SKU. */
  public record LineRequest(@NotNull UUID skuId, @Positive long quantity, UUID flashSaleLineId) {
    public LineRequest(UUID skuId, long quantity) { this(skuId, quantity, null); }
  }
  public record SellerShippingQuote(@NotNull UUID sellerId, @NotNull UUID shippingQuoteId) {}

  public record SellerOrderSummary(UUID id, UUID sellerId, String status,
      BigDecimal subtotal, long shippingFee, String currency) {}

  public record Response(UUID id, String status, BigDecimal subtotal, long shippingTotal, BigDecimal totalAmount, String currency,
      List<SellerOrderSummary> sellerOrders, Instant createdAt, Instant updatedAt) {}
}
