package com.example.order_service.service;



import com.example.order_service.client.CheckoutClients;
import com.example.order_service.client.CheckoutClients.*;
import com.example.order_service.dto.OrderDtos;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.entity.OrderItemEntity;
import com.example.order_service.repository.OrderPersistence;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.model.OrderStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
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
  private final CheckoutClients clients;
  private final CartService cart;
  private final long reservationTtlSeconds;
  public OrderApplicationService(OrderRepository orders, OrderPersistence persistence, CheckoutClients clients,
    CartService cart, @Value("${app.order.reservation-ttl-seconds}") long reservationTtlSeconds) {
    this.orders = orders; this.persistence = persistence; this.clients = clients; this.cart = cart;
    this.reservationTtlSeconds = reservationTtlSeconds;
  }

  public OrderDtos.Response create(OrderDtos.CreateRequest request, String idempotencyKey) {
    UUID customerId = callerId();
    if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 160)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key header (1-160 chars) is required.");
    var existing = orders.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
    if (existing.isPresent()) return response(existing.get());
    String customerEmail = callerEmail();
    if (customerEmail == null)
      throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Add an email address to your account before placing an order.");

    UUID orderId = UUID.nameUUIDFromBytes((customerId + ":" + idempotencyKey).getBytes(StandardCharsets.UTF_8));
    Address address = clients.address(request.addressId());
    if (address == null || !customerId.equals(address.userId()))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Delivery address does not belong to the authenticated customer.");
    if (!hasText(address.city()) || !hasText(address.addressLine1()) || !hasText(address.recipientName())
        || !hasText(address.recipientPhoneE164()) || !hasText(address.district()) || !hasText(address.ward()))
      throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Delivery address is missing required snapshot fields.");
    ShippingQuoteDetails shippingQuote;

    Map<UUID, Long> quantities = new TreeMap<>();
    for (var line : request.items()) quantities.merge(line.skuId(), line.quantity(), Math::addExact);
    Instant expiresAt = Instant.now().plusSeconds(reservationTtlSeconds);
    List<PreparedItem> prepared = new ArrayList<>();
    List<Reservation> reservations = new ArrayList<>();
    Set<UUID> orderSellerIds = new HashSet<>();
    Set<UUID> warehouseIds = new HashSet<>();
    BigDecimal subtotal = BigDecimal.ZERO;
    String currency = null;
    UUID pickupAddressId = null;
    try {
      for (var line : quantities.entrySet()) {
        Sku sku = clients.sku(line.getKey());
        if (!"ACTIVE".equals(sku.skuStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "SKU is not active: " + sku.id());
        Listing listing = clients.listing(sku.listingId());
        orderSellerIds.add(listing.sellerId());
        if (orderSellerIds.size() > 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An order can contain items from only one seller. Checkout creates one order per seller.");
        if (!"APPROVED".equals(listing.listingStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Listing is not available: " + listing.id());
        if (currency != null && !currency.equals(sku.currency())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An order cannot mix currencies.");
        if (!"VND".equals(sku.currency())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Carrier checkout currently supports VND orders only.");
        if (sku.warehouseAddressId() == null)
          throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "SKU has no assigned seller warehouse: " + sku.id());
        warehouseIds.add(sku.warehouseAddressId());
        currency = sku.currency();
        Inventory inventory = clients.inventoryForSku(sku.id());
        UUID itemId = UUID.nameUUIDFromBytes((orderId + ":" + sku.id()).getBytes(StandardCharsets.UTF_8));
        String reservationKey = "order:" + orderId + ":sku:" + sku.id();
        Reservation reservation = clients.reserve(inventory, orderId, line.getValue(), reservationKey, expiresAt);
        if (reservation == null || !("ACTIVE".equals(reservation.reservationStatus())))
          throw new ResponseStatusException(HttpStatus.CONFLICT, "Inventory reservation is not active for SKU " + sku.id());
        reservations.add(reservation);
        prepared.add(new PreparedItem(itemId, sku, listing, inventory, reservation, line.getValue()));
        subtotal = subtotal.add(sku.price().multiply(BigDecimal.valueOf(line.getValue())));
      }
      long totalQuantity = prepared.stream().mapToLong(PreparedItem::quantity).sum();
      if (totalQuantity > 60) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An order may contain at most 60 units for carrier quoting.");
      if (!"GHN".equals(request.shipping().provider()))
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Checkout currently supports GHN staging only.");
      if (warehouseIds.size() > 1)
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An order can only ship from one seller warehouse. Checkout creates one order per warehouse.");
      UUID sellerId = orderSellerIds.iterator().next();
      UUID warehouseId = warehouseIds.iterator().next();
      pickupAddressId = warehouseId;
      SellerPickupAddress warehouse = clients.sellerPickupAddress(sellerId, warehouseId);
      if (warehouse == null) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Seller has no warehouse/business address.");
      String pickupProvince = warehouse.city() == null ? warehouse.region() : warehouse.city();
      String destinationProvince = address.city() == null ? address.region() : address.city();
      if (!hasText(pickupProvince) || !hasText(warehouse.ward()) || !hasText(warehouse.addressLine1())
          || !hasText(destinationProvince) || !hasText(address.ward()) || !hasText(address.addressLine1()))
        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Seller pickup or customer delivery address is incomplete.");
      int minimumWeight = Math.toIntExact(totalQuantity * 500L);
      int weightGrams = Math.max(request.shipping().weightGrams(), minimumWeight);
      OrderDtos.ShippingRequest serverShipping = new OrderDtos.ShippingRequest(
        "GHN", pickupProvince, warehouse.district(), warehouse.ward(), addressLine(warehouse.addressLine1(), warehouse.addressLine2()),
        destinationProvince, address.district(), address.ward(), addressLine(address.addressLine1(), address.addressLine2()),
        weightGrams, subtotal.setScale(0, RoundingMode.CEILING).longValueExact(),
        Math.max(20, request.shipping().lengthCm() == null ? 0 : request.shipping().lengthCm()),
        Math.max(15, request.shipping().widthCm() == null ? 0 : request.shipping().widthCm()),
        Math.max(10, request.shipping().heightCm() == null ? 0 : request.shipping().heightCm()),
        null, null, null, null
      );
      var quoted = clients.shippingQuote(request.shippingQuoteId());
      if (quoted == null || !quoted.deliveryAvailable() || quoted.expiresAt() == null || !quoted.expiresAt().isAfter(Instant.now()))
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Shipping quote is unavailable or expired; request a new quote.");
      if (!"VND".equals(quoted.currency()) || !"GHN".equals(quoted.provider()) || !serverShipping.equals(quoted.request()))
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Shipping quote no longer matches this checkout. Request a new quote.");
      shippingQuote = quoted;
    } catch (RuntimeException ex) {
      for (Reservation reservation : reservations) {
        try { clients.release(reservation.id()); } catch (RuntimeException ignored) { /* expiry is the final compensation */ }
      }
      throw ex;
    }

    OrderEntity order = new OrderEntity();
    order.setId(orderId); order.setCustomerId(customerId); order.setCustomerEmail(customerEmail);
    order.setStatus("PENDING"); order.setSubtotal(subtotal);
    order.setShippingFee(shippingQuote.amount()); order.setShippingProvider(shippingQuote.provider()); order.setShippingQuoteId(shippingQuote.id());
    order.setPickupAddressId(pickupAddressId);
    order.setCurrency(currency == null ? "VND" : currency); order.setIdempotencyKey(idempotencyKey);
    order.setAddressId(address.id()); order.setRecipientName(address.recipientName());
    order.setRecipientPhone(address.recipientPhoneE164()); order.setCountryCode(address.countryCode() == null ? "VN" : address.countryCode());
    order.setPostalCode(address.postalCode()); order.setRegion(address.region()); order.setCity(address.city());
    order.setDistrict(address.district()); order.setWard(address.ward()); order.setAddressLine1(address.addressLine1()); order.setAddressLine2(address.addressLine2());
    for (PreparedItem value : prepared) {
      OrderItemEntity item = new OrderItemEntity(); item.setOrder(order); item.setSkuId(value.sku.id()); item.setListingId(value.listing.id());
      item.setId(value.itemId);
      item.setSellerId(value.listing.sellerId()); item.setInventoryId(value.inventory.id()); item.setReservationId(value.reservation.id());
      item.setQuantity(value.quantity); item.setUnitPrice(value.sku.price()); item.setCurrency(value.sku.currency()); item.setSkuLabel(value.sku.sellerSku());
      order.getItems().add(item);
    }
    try {
      OrderDtos.Response result = response(persistence.saveCreated(order));
      try { cart.removeOrderedSkus(customerId, quantities.keySet()); }
      catch (RuntimeException ignored) { /* the order is already durable; cart cleanup is best-effort */ }
      return result;
    } catch (RuntimeException ex) {
      // A concurrent retry with the same key may have committed the same order and reservation.
      var concurrent = orders.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
      if (concurrent.isPresent()) return response(concurrent.get());
      for (Reservation reservation : reservations) {
        try { clients.release(reservation.id()); } catch (RuntimeException ignored) { /* expiry is the final compensation */ }
      }
      throw ex;
    }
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
    if (order.getMasterOrderId() != null && OrderStatus.PROCESSING == current) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "This seller order belongs to a checkout Saga still processing. Cancel the whole checkout via /api/v1/checkouts/{masterOrderId}/cancel.");
    }
    if (!current.allowsCustomerCancellation())
      throw new ResponseStatusException(HttpStatus.CONFLICT, "An order cannot be cancelled after carrier pickup or in its current terminal state.");
    if (!clients.cancelShipment(orderId, customerId))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "The carrier has picked up this order or GHN refused cancellation.");

    for (OrderItemEntity item : order.getItems()) {
      Reservation reservation = clients.reservation(item.getReservationId());
      if (reservation == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not verify inventory reservation state.");
      if ("ACTIVE".equals(reservation.reservationStatus())) clients.release(item.getReservationId());
      else if ("COMMITTED".equals(reservation.reservationStatus())) clients.restock(item.getInventoryId(), item.getQuantity(), "cancel:" + item.getId());
    }
    return response(persistence.transition(order, "CANCELLED", "OrderCancelled", "order.cancelled.v1"));
  }

  private String addressLine(String line1, String line2) { return line2 == null || line2.isBlank() ? line1 : line1 + ", " + line2; }
  private boolean hasText(String value) { return value != null && !value.isBlank(); }

  private OrderEntity owned(UUID id) {
    return orders.findByIdAndCustomerId(id, callerId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
  }
  private UUID callerId() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (!(auth instanceof JwtAuthenticationToken jwt)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer authentication is required.");
    try { return UUID.fromString(jwt.getToken().getSubject()); }
    catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid customer subject claim."); }
  }
  private String callerEmail() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth instanceof JwtAuthenticationToken jwt) {
      String email = jwt.getToken().getClaimAsString("email");
      return email == null || email.isBlank() ? null : email.trim();
    }
    return null;
  }
  private OrderDtos.Response response(OrderEntity order) {
    return new OrderDtos.Response(order.getId(), order.getCustomerId(), order.getStatus(), order.getSubtotal(), order.getShippingFee(),
      order.getShippingProvider(), order.getShippingQuoteId(), order.getCurrency(),
      order.getAddressId(), order.getRecipientName(), order.getRecipientPhone(), order.getCountryCode(), order.getPostalCode(), order.getRegion(),
      order.getCity(), order.getDistrict(), order.getWard(), order.getAddressLine1(), order.getAddressLine2(), order.getItems().stream()
        .map(i -> new OrderDtos.LineResponse(i.getId(), i.getSkuId(), i.getListingId(), i.getSellerId(), i.getQuantity(), i.getUnitPrice(), i.getCurrency(), i.getSkuLabel())).toList(),
      order.getCreatedAt(), order.getUpdatedAt());
  }
  private record PreparedItem(UUID itemId, Sku sku, Listing listing, Inventory inventory, Reservation reservation, long quantity) {}
}
