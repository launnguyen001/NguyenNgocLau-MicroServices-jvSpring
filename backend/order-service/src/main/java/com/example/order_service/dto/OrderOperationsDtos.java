package com.example.order_service.dto;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
public final class OrderOperationsDtos {
 private OrderOperationsDtos(){}
 public record DeliveryAddress(String recipientName,String recipientPhone,String countryCode,String postalCode,String region,String city,String district,String ward,String addressLine1,String addressLine2){}
 public record SellerOrderResponse(UUID id,UUID customerId,String status,BigDecimal sellerSubtotal,long shippingFee,String shippingProvider,String currency,UUID sellerId,DeliveryAddress deliveryAddress,List<OrderDtos.LineResponse> items,Instant createdAt,Instant updatedAt){}
}