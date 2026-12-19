package com.example.order_service.event;

import com.example.order_service.entity.OrderEntity;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Business payload for order events; transport metadata belongs to EventEnvelope. */
public record OrderEvent(UUID orderId, UUID customerId, String customerEmail, String status,
  BigDecimal subtotal, long shippingFee, String shippingProvider, UUID shippingQuoteId,
  UUID pickupAddressId, String currency, AddressSnapshot address, List<Line> items) {
  public record AddressSnapshot(String recipientName, String recipientPhone, String countryCode,
    String postalCode, String region, String city, String district, String ward,
    String addressLine1, String addressLine2) {}
  public record Line(UUID itemId, UUID skuId, UUID listingId, UUID sellerId,
    UUID inventoryId, UUID reservationId, long quantity, BigDecimal unitPrice, String currency, String skuLabel) {}
  public static OrderEvent from(OrderEntity order) {
    return new OrderEvent(order.getId(), order.getCustomerId(), order.getCustomerEmail(), order.getStatus(),
      order.getSubtotal(), order.getShippingFee(), order.getShippingProvider(), order.getShippingQuoteId(),
      order.getPickupAddressId(), order.getCurrency(), new AddressSnapshot(order.getRecipientName(),
      order.getRecipientPhone(), order.getCountryCode(), order.getPostalCode(), order.getRegion(), order.getCity(),
      order.getDistrict(), order.getWard(), order.getAddressLine1(), order.getAddressLine2()),
      order.getItems().stream().map(i -> new Line(i.getId(), i.getSkuId(), i.getListingId(), i.getSellerId(),
        i.getInventoryId(), i.getReservationId(), i.getQuantity(), i.getUnitPrice(), i.getCurrency(), i.getSkuLabel())).toList());
  }
}
