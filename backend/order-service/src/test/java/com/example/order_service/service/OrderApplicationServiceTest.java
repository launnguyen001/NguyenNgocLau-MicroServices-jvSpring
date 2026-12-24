package com.example.order_service.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.order_service.entity.OrderEntity;
import com.example.order_service.repository.OrderPersistence;
import com.example.order_service.repository.OrderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

class OrderApplicationServiceTest {
  private OrderRepository orders;
  private OrderPersistence persistence;
  private OrderApplicationService service;
  private UUID customerId;
  private UUID orderId;

  @BeforeEach
  void setUp() {
    orders = mock(OrderRepository.class);
    persistence = mock(OrderPersistence.class);
    service = new OrderApplicationService(orders, persistence);
    customerId = UUID.randomUUID();
    orderId = UUID.randomUUID();
    Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "HS256")
      .subject(customerId.toString()).issuedAt(Instant.now())
      .expiresAt(Instant.now().plusSeconds(3600)).build();
    org.springframework.security.core.context.SecurityContextHolder.getContext()
      .setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
  }

  @AfterEach
  void clearSecurityContext() {
    org.springframework.security.core.context.SecurityContextHolder.clearContext();
  }

  @Test
  void readsOnlyAnOrderOwnedByTheAuthenticatedCustomer() {
    OrderEntity order = order("PENDING");
    when(orders.findByIdAndCustomerId(orderId, customerId)).thenReturn(Optional.of(order));

    var response = service.get(orderId);

    assertEquals(orderId, response.id());
    assertEquals(customerId, response.customerId());
    assertEquals("PENDING", response.status());
  }

  @Test
  void returnsNotFoundForAnOrderOwnedByAnotherCustomer() {
    when(orders.findByIdAndCustomerId(orderId, customerId)).thenReturn(Optional.empty());

    var error = assertThrows(ResponseStatusException.class, () -> service.get(orderId));

    assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
  }

  @Test
  void requestsCancellationForAnEligibleOrder() {
    OrderEntity order = order("CONFIRMED");
    when(orders.findLockedByIdAndCustomerId(orderId, customerId)).thenReturn(Optional.of(order));
    when(persistence.requestCancellation(order, "CANCELLED", "CUSTOMER", "CUSTOMER_REQUESTED",
      "Customer requested order cancellation.")).thenReturn(order);

    var response = service.cancel(orderId);

    assertEquals("CONFIRMED", response.status());
    verify(persistence).requestCancellation(order, "CANCELLED", "CUSTOMER", "CUSTOMER_REQUESTED",
      "Customer requested order cancellation.");
  }

  @Test
  void rejectsCancellationAfterCarrierPickup() {
    OrderEntity order = order("PICKUP");
    when(orders.findLockedByIdAndCustomerId(orderId, customerId)).thenReturn(Optional.of(order));

    var error = assertThrows(ResponseStatusException.class, () -> service.cancel(orderId));

    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    verifyNoInteractions(persistence);
  }

  private OrderEntity order(String status) {
    OrderEntity order = new OrderEntity();
    order.setId(orderId);
    order.setCustomerId(customerId);
    order.setStatus(status);
    order.setSubtotal(BigDecimal.ZERO);
    order.setShippingFee(0);
    order.setShippingProvider("GHN");
    order.setCurrency("VND");
    order.setAddressId(UUID.randomUUID());
    order.setRecipientName("Customer");
    order.setRecipientPhone("+84901234567");
    order.setCountryCode("VN");
    order.setCity("Hà Nội");
    order.setAddressLine1("1 Phố Nhận");
    return order;
  }
}
