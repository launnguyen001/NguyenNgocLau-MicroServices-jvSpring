package com.example.order_service.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.order_service.client.CheckoutClients;
import com.example.order_service.dto.OrderDtos;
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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

class OrderApplicationServiceTest {
  private OrderRepository orders;
  private OrderPersistence persistence;
  private CheckoutClients clients;
  private CartService cart;
  private OrderApplicationService service;
  private UUID customerId;
  private UUID addressId;
  private UUID sellerId;
  private UUID warehouseId;
  private UUID skuId;
  private UUID quoteId;

  @BeforeEach
  void setUp() {
    orders = mock(OrderRepository.class);
    persistence = mock(OrderPersistence.class);
    clients = mock(CheckoutClients.class);
    cart = mock(CartService.class);
    service = new OrderApplicationService(orders, persistence, clients, cart);
    customerId = UUID.randomUUID();
    addressId = UUID.randomUUID();
    sellerId = UUID.randomUUID();
    warehouseId = UUID.randomUUID();
    skuId = UUID.randomUUID();
    quoteId = UUID.randomUUID();
    Instant now = Instant.now();
    Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "HS256")
      .subject(customerId.toString()).claim("email", "customer@example.test")
      .issuedAt(now).expiresAt(now.plusSeconds(3600)).build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
      List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
    when(orders.findByCustomerIdAndIdempotencyKey(any(), anyString())).thenReturn(Optional.empty());
    when(clients.address(addressId)).thenReturn(new CheckoutClients.Address(addressId, customerId,
      "Customer", "+84901234567", "VN", null, "Hà Nội", "Hà Nội", "Ba Đình", "Phúc Xá", "1 Phố Nhận", null));
    when(clients.sku(skuId)).thenReturn(new CheckoutClients.Sku(skuId, UUID.randomUUID(), "SKU-1",
      new BigDecimal("150000"), "VND", "ACTIVE", warehouseId));
    UUID productId = UUID.randomUUID();
    when(clients.listing(any())).thenReturn(new CheckoutClients.Listing(UUID.randomUUID(), productId,
      sellerId, "Test listing", "APPROVED"));
    when(clients.product(productId)).thenReturn(new CheckoutClients.Product(productId, UUID.randomUUID(),
      UUID.randomUUID(), "Test product", "test-product"));
    when(clients.inventoryForSku(skuId)).thenReturn(new CheckoutClients.Inventory(UUID.randomUUID(), skuId, 10, 1));
    when(clients.reserve(any(), any(), anyLong(), anyString())).thenAnswer(invocation -> {
      var inventory = (CheckoutClients.Inventory) invocation.getArgument(0);
      return new CheckoutClients.Reservation(UUID.randomUUID(), inventory.id(), invocation.getArgument(1),
        invocation.getArgument(2), "ACTIVE", null, null);
    });
    when(clients.sellerPickupAddress(sellerId, warehouseId)).thenReturn(new CheckoutClients.SellerPickupAddress(
      warehouseId, sellerId, "WAREHOUSE", "VN", null, "Hà Nội", "Hà Nội", "Cầu Giấy", "Dịch Vọng",
      "12 Phố Kho", null));
    when(persistence.saveCreated(any())).thenAnswer(invocation -> invocation.getArgument(0));
  }

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void createsOrderFromTheCustomerOwnedPrequotedShippingFee() {
    var shipping = requestShipping();
    var quotedRequest = new OrderDtos.ShippingRequest("GHN", "Hà Nội", "Cầu Giấy", "Dịch Vọng", "12 Phố Kho",
      "Hà Nội", "Ba Đình", "Phúc Xá", "1 Phố Nhận", 500, 150000L, 20, 15, 10, null, null, null, null);
    when(clients.shippingQuote(quoteId)).thenReturn(new CheckoutClients.ShippingQuoteDetails(quoteId, "GHN",
      25000, "VND", true, Instant.now().plusSeconds(300), quotedRequest));

    var response = service.create(createRequest(shipping), "checkout:test-key");

    assertEquals(quoteId, response.shippingQuoteId());
    assertEquals(25000, response.shippingFee());
    verify(clients).shippingQuote(quoteId);
    verify(persistence).saveCreated(argThat(order -> quoteId.equals(order.getShippingQuoteId())
      && order.getShippingFee() == 25000
      && order.getItems().get(0).getProductId() != null
      && order.getItems().get(0).getBrandId() != null
      && order.getItems().get(0).getCategoryId() != null));
  }

  @Test
  void rejectsBlankWarehouseWardBeforeCreatingAnOrder() {
    when(clients.sellerPickupAddress(sellerId, warehouseId)).thenReturn(new CheckoutClients.SellerPickupAddress(
      warehouseId, sellerId, "WAREHOUSE", "VN", null, "Hà Nội", "Hà Nội", "Cầu Giấy", " ", "12 Phố Kho", null));

    var error = assertThrows(ResponseStatusException.class,
      () -> service.create(createRequest(requestShipping()), "checkout:blank-ward"));

    assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, error.getStatusCode());
    verify(clients, never()).shippingQuote(any());
    verify(persistence, never()).saveCreated(any());
    verify(clients).release(any());
  }

  private OrderDtos.CreateRequest createRequest(OrderDtos.ShippingRequest shipping) {
    return new OrderDtos.CreateRequest(addressId, quoteId,
      List.of(new OrderDtos.LineRequest(skuId, 1)), shipping);
  }

  private OrderDtos.ShippingRequest requestShipping() {
    return new OrderDtos.ShippingRequest("GHN", null, null, null, null, null, null, null, null,
      500, 0L, 20, 15, 10, null, null, null, null);
  }
}
