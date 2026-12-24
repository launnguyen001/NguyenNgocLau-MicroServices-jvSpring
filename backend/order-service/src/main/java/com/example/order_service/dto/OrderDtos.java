package com.example.order_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderDtos {
  private OrderDtos() {}
  public record CreateRequest(@NotNull UUID addressId, @NotNull UUID shippingQuoteId,
    @NotEmpty @Size(max=50) List<@Valid LineRequest> items,
    @NotNull @Valid ShippingRequest shipping,
    String sourceOrder, UUID flashSaleLineId) {
    public CreateRequest(UUID addressId, UUID shippingQuoteId, List<LineRequest> items, ShippingRequest shipping) {
      this(addressId, shippingQuoteId, items, shipping, null, null);
    }
  }
  public record ShippingRequest(@NotBlank @Pattern(regexp="GHN") String provider,
    String pickupProvince, String pickupDistrict, String pickupWard, String pickupAddress,
    String destinationProvince, String destinationDistrict, String destinationWard,
    String destinationAddress, @Positive int weightGrams, @PositiveOrZero Long declaredValueVnd,
    @PositiveOrZero Integer lengthCm, @PositiveOrZero Integer widthCm, @PositiveOrZero Integer heightCm,
    Integer fromDistrictId, String fromWardCode, Integer toDistrictId, String toWardCode) {}
  public record LineRequest(@NotNull UUID skuId, @Positive long quantity, UUID flashSaleLineId) {
    public LineRequest(UUID skuId, long quantity) { this(skuId, quantity, null); }
  }
  public record LineResponse(UUID id, UUID skuId, UUID listingId, UUID productId, UUID sellerId, UUID brandId, UUID categoryId, long quantity,
    BigDecimal unitPrice, String currency, String skuLabel, UUID flashSaleCampaignId,
    UUID flashSaleLineId, BigDecimal flashSaleSalePrice) {}
  public record Response(UUID id, UUID customerId, String status, BigDecimal subtotal, long shippingFee,
    String shippingProvider, UUID shippingQuoteId, String currency,
    UUID addressId, String recipientName, String recipientPhone, String countryCode, String postalCode,
    String region, String city, String district, String ward, String addressLine1, String addressLine2,
    List<LineResponse> items, Instant createdAt, Instant updatedAt) {}
}
