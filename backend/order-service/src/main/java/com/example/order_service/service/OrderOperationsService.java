package com.example.order_service.service;

import com.example.order_service.client.CheckoutClients;
import com.example.order_service.dto.OrderDtos;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.entity.OrderItemEntity;
import com.example.order_service.repository.OrderPersistence;
import com.example.order_service.model.OrderStatus;
import com.example.order_service.repository.OrderRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderOperationsService {
  private final OrderRepository orders;
  private final OrderPersistence persistence;
  private final CheckoutClients clients;
  private final com.example.order_service.saga.service.SellerConfirmationSagaService confirmations;

  public OrderOperationsService(OrderRepository orders, OrderPersistence persistence, CheckoutClients clients,
      com.example.order_service.saga.service.SellerConfirmationSagaService confirmations) {
    this.orders = orders;
    this.persistence = persistence;
    this.clients = clients;
    this.confirmations = confirmations;
  }

  @Transactional
  public OrderDtos.Response updateSellerStatus(UUID orderId, String nextStatus, String reasonCode, String reasonDescription) {
    JwtAuthenticationToken jwt = caller();
    requireAuthority(jwt, "ROLE_SELLER");
    OrderEntity order = lockOrder(orderId);
    UUID sellerId = singleSeller(order);
    UUID userId = subject(jwt);
    if (!sellerIds(jwt).contains(sellerId)
        || !clients.hasSellerPermission(sellerId, userId, "order:manage")) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller membership does not grant order:manage for this order.");
    }
    return transition(order, nextStatus, "SELLER", reasonCode, reasonDescription);
  }

  @Transactional
  public OrderDtos.Response updateAdminStatus(UUID orderId, String nextStatus, String reasonCode, String reasonDescription) {
    JwtAuthenticationToken jwt = caller();
    requireAuthority(jwt, "ROLE_ADMIN");
    OrderEntity order = lockOrder(orderId);
    singleSeller(order);
    return transition(order, nextStatus, "ADMIN", reasonCode, reasonDescription);
  }

  private OrderDtos.Response transition(OrderEntity order, String requestedStatus, String actorType,
      String reasonCode, String reasonDescription) {
    OrderStatus target;
    try {
      target = OrderStatus.valueOf(requestedStatus == null ? "" : requestedStatus.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown order status.");
    }
    OrderStatus current = OrderStatus.valueOf(order.getStatus());
    if (order.getCancelRequestedStatus() != null)
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Order cancellation is already being processed.");
    if (!"CUSTOMER".equals(actorType) && target == OrderStatus.CANCELLED)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Seller/Admin cancellation must use CANT_DELIVER.");
    if (target == current) return response(order);
    if (!current.canTransitionTo(target)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Illegal order transition: " + current + " -> " + target);
    }
    if ((target == OrderStatus.CANCELLED || target == OrderStatus.CANT_DELIVER)
        && (reasonCode == null || reasonCode.isBlank() || reasonDescription == null || reasonDescription.isBlank())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cancellation reason code and description are required.");
    }
    if (target == OrderStatus.CONFIRMED) {
      confirmations.requestConfirmation(order, actorType);
      // Keep the public status PENDING until Product confirms the inventory commit.
      return response(order);
    }

    if (target == OrderStatus.PACKING) {
      return response(persistence.transition(order, target.name(), "OrderPacking", "order.packing.v1"));
    }

    if (target == OrderStatus.READY) {
      return response(persistence.transition(order, target.name(), "OrderReady", "order.ready.v1"));
    }

    if (target == OrderStatus.CANCELLED || target == OrderStatus.CANT_DELIVER) {
      if (target == OrderStatus.CANCELLED && !current.allowsCustomerCancellation())
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Order cannot be cancelled in its current state.");
      if (target == OrderStatus.CANT_DELIVER && !java.util.EnumSet.of(
          OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.PACKING, OrderStatus.READY).contains(current))
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Seller/Admin can only cancel before carrier pickup.");
      return response(persistence.requestCancellation(order, target.name(), actorType,
          reasonCode.trim(), reasonDescription.trim()));
    }

    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
        "This order status is managed by the Order or Shipping workflow, not a manual seller update.");
  }

  private OrderEntity lockOrder(UUID id) {
    return orders.findLockedById(id).orElseThrow(
        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
  }

  private UUID singleSeller(OrderEntity order) {
    Set<UUID> sellers = new HashSet<>();
    for (OrderItemEntity item : order.getItems()) sellers.add(item.getSellerId());
    if (sellers.size() != 1) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Order operations require a single-seller order.");
    }
    return sellers.iterator().next();
  }

  private JwtAuthenticationToken caller() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (!(auth instanceof JwtAuthenticationToken jwt)) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated JWT is required.");
    }
    return jwt;
  }

  private void requireAuthority(JwtAuthenticationToken jwt, String authority) {
    if (jwt.getAuthorities().stream().noneMatch(a -> authority.equals(a.getAuthority()))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, authority + " is required.");
    }
  }

  private UUID subject(JwtAuthenticationToken jwt) {
    try {
      return UUID.fromString(jwt.getToken().getSubject());
    } catch (IllegalArgumentException ex) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid JWT subject.");
    }
  }

  private List<UUID> sellerIds(JwtAuthenticationToken jwt) {
    Object claim = jwt.getToken().getClaims().get("seller_ids");
    if (!(claim instanceof Collection<?> values)) return List.of();
    try {
      return values.stream().filter(String.class::isInstance).map(String.class::cast).map(UUID::fromString).toList();
    } catch (IllegalArgumentException ex) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid seller_ids claim.");
    }
  }

  private OrderDtos.Response response(OrderEntity o) {
    return new OrderDtos.Response(o.getId(), o.getCustomerId(), o.getStatus(), o.getSubtotal(),
        o.getShippingFee(), o.getShippingProvider(), o.getShippingQuoteId(), o.getCurrency(),
        o.getAddressId(), o.getRecipientName(), o.getRecipientPhone(), o.getCountryCode(),
        o.getPostalCode(), o.getRegion(), o.getCity(), o.getDistrict(), o.getWard(),
        o.getAddressLine1(), o.getAddressLine2(),
        o.getItems().stream().map(i -> new OrderDtos.LineResponse(i.getId(), i.getSkuId(),
            i.getListingId(), i.getProductId(), i.getSellerId(), i.getBrandId(), i.getCategoryId(), i.getQuantity(), i.getUnitPrice(), i.getCurrency(),
            i.getSkuLabel(), i.getFlashSaleCampaignId(), i.getFlashSaleLineId(), i.getFlashSaleSalePrice())).toList(), o.getCreatedAt(), o.getUpdatedAt());
  }
}
