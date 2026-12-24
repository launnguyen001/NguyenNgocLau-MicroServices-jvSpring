package com.example.order_service.service;



import com.example.order_service.dto.OrderDtos;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.entity.OrderItemEntity;
import com.example.order_service.repository.OrderPersistence;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.model.OrderStatus;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderApplicationService {
  private final OrderRepository orders;
  private final OrderPersistence persistence;
  public OrderApplicationService(OrderRepository orders, OrderPersistence persistence) {
    this.orders = orders;
    this.persistence = persistence;
  }

  @Transactional(readOnly = true)
  public OrderDtos.Response get(UUID orderId) { return response(owned(orderId)); }

  @Transactional
  public OrderDtos.Response cancel(UUID orderId) {
    UUID customerId = callerId();
    OrderEntity order = orders.findLockedByIdAndCustomerId(orderId, customerId)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
    if ("CANCELLED".equals(order.getStatus())) return response(order);
    OrderStatus current = OrderStatus.valueOf(order.getStatus());
    if (order.getMasterOrderId() != null && current == OrderStatus.PROCESSING)
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Checkout is still processing. Cancel the checkout using its master order endpoint.");
    if (!current.allowsCustomerCancellation())
      throw new ResponseStatusException(HttpStatus.CONFLICT, "An order cannot be cancelled after carrier pickup or in its current terminal state.");
    return response(persistence.requestCancellation(order, "CANCELLED", "CUSTOMER",
        "CUSTOMER_REQUESTED", "Customer requested order cancellation."));
  }

  private OrderEntity owned(UUID id) {
    return orders.findByIdAndCustomerId(id, callerId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
  }
  private UUID callerId() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (!(auth instanceof JwtAuthenticationToken jwt)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer authentication is required.");
    try { return UUID.fromString(jwt.getToken().getSubject()); }
    catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid customer subject claim."); }
  }
  private OrderDtos.Response response(OrderEntity order) {
    return new OrderDtos.Response(order.getId(), order.getCustomerId(), order.getStatus(), order.getSubtotal(), order.getShippingFee(),
      order.getShippingProvider(), order.getShippingQuoteId(), order.getCurrency(),
      order.getAddressId(), order.getRecipientName(), order.getRecipientPhone(), order.getCountryCode(), order.getPostalCode(), order.getRegion(),
      order.getCity(), order.getDistrict(), order.getWard(), order.getAddressLine1(), order.getAddressLine2(), order.getItems().stream()
        .map(i -> new OrderDtos.LineResponse(i.getId(), i.getSkuId(), i.getListingId(), i.getProductId(), i.getSellerId(), i.getBrandId(), i.getCategoryId(), i.getQuantity(), i.getUnitPrice(), i.getCurrency(), i.getSkuLabel(), i.getFlashSaleCampaignId(), i.getFlashSaleLineId(), i.getFlashSaleSalePrice())).toList(),
      order.getCreatedAt(), order.getUpdatedAt());
  }
}
