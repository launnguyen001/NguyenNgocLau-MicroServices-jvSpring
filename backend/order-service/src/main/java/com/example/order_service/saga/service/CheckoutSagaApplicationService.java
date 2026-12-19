package com.example.order_service.saga.service;

import com.example.order_service.client.CheckoutClients;
import com.example.order_service.client.CheckoutClients.*;
import com.example.order_service.dto.CheckoutDtos;
import com.example.order_service.entity.MasterOrderEntity;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.entity.OrderItemEntity;
import com.example.order_service.event.EventEnvelope;
import com.example.order_service.repository.MasterOrderRepository;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.saga.entity.SagaInstanceEntity;
import com.example.order_service.saga.entity.SagaStepEntity;
import com.example.order_service.saga.model.SagaStatus;
import com.example.order_service.saga.model.SagaStepStatus;
import com.example.order_service.saga.model.SagaStepType;
import com.example.order_service.saga.repository.SagaInstanceRepository;
import com.example.order_service.saga.repository.SagaStepRepository;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CheckoutSagaApplicationService {
  private static final String RESERVE_TOPIC = "inventory.reserve.command.v1";

  private final MasterOrderRepository masterOrders;
  private final OrderRepository orders;
  private final SagaInstanceRepository sagas;
  private final SagaStepRepository steps;
  private final CheckoutClients clients;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final long reservationTtlSeconds;
  private final CheckoutSagaResultService sagaResults;

  public CheckoutSagaApplicationService(MasterOrderRepository masterOrders, OrderRepository orders,
      SagaInstanceRepository sagas, SagaStepRepository steps, CheckoutClients clients,
      JdbcTemplate jdbc, ObjectMapper json, CheckoutSagaResultService sagaResults,
      @Value("${app.order.reservation-ttl-seconds}") long reservationTtlSeconds) {
    this.masterOrders = masterOrders;
    this.orders = orders;
    this.sagas = sagas;
    this.steps = steps;
    this.clients = clients;
    this.jdbc = jdbc;
    this.json = json;
    this.sagaResults = sagaResults;
    this.reservationTtlSeconds = reservationTtlSeconds;
  }

  @Transactional
  public CheckoutDtos.Response create(CheckoutDtos.CreateRequest request, String idempotencyKey) {
    UUID customerId = callerId();
    if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 160) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key header (1-160 chars) is required.");
    }
    var existing = masterOrders.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
    if (existing.isPresent()) return response(existing.get());

    String customerEmail = callerEmail();
    if (customerEmail == null) {
      throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Add an email address before checkout.");
    }

    Address address = clients.address(request.addressId());
    if (address == null || !customerId.equals(address.userId())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Delivery address does not belong to the authenticated customer.");
    }
    validateAddress(address);

    Map<UUID, Long> quantities = new TreeMap<>();
    for (var line : request.items()) quantities.merge(line.skuId(), line.quantity(), Math::addExact);
    if (quantities.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Checkout has no items.");

    UUID masterOrderId = UUID.nameUUIDFromBytes((customerId + ":checkout:" + idempotencyKey).getBytes(StandardCharsets.UTF_8));
    Map<UUID, SellerGroup> groups = new TreeMap<>();
    String currency = null;
    for (var line : quantities.entrySet()) {
      Sku sku = clients.sku(line.getKey());
      if (sku == null || !"ACTIVE".equals(sku.skuStatus())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "SKU is not active: " + line.getKey());
      }
      Listing listing = clients.listing(sku.listingId());
      if (listing == null || !"APPROVED".equals(listing.listingStatus())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Listing is not available for SKU: " + line.getKey());
      }
      if (currency != null && !currency.equals(sku.currency())) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A checkout cannot mix currencies.");
      }
      if (!"VND".equals(sku.currency())) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Carrier checkout currently supports VND only.");
      }
      if (sku.warehouseAddressId() == null) {
        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "SKU has no seller warehouse: " + sku.id());
      }
      Inventory inventory = clients.inventoryForSku(sku.id());
      SellerGroup group = groups.computeIfAbsent(listing.sellerId(), SellerGroup::new);
      group.add(sku, listing, inventory, line.getValue());
      currency = sku.currency();
    }

    Map<UUID, UUID> quoteIds = new HashMap<>();
    for (var quote : request.sellerShippingQuotes()) {
      if (quoteIds.put(quote.sellerId(), quote.shippingQuoteId()) != null) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate shipping quote for seller " + quote.sellerId());
      }
    }
    if (!quoteIds.keySet().equals(groups.keySet())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid shipping quote is required for every seller in the checkout.");
    }

    Instant now = Instant.now();
    Instant expiresAt = now.plusSeconds(reservationTtlSeconds);
    MasterOrderEntity master = new MasterOrderEntity();
    master.setId(masterOrderId);
    master.setCustomerId(customerId);
    master.setStatus("PROCESSING");
    master.setCurrency(currency);
    master.setIdempotencyKey(idempotencyKey);

    BigDecimal masterSubtotal = BigDecimal.ZERO;
    List<OrderEntity> sellerOrders = new ArrayList<>();
    for (SellerGroup group : groups.values()) {
      ShippingQuoteDetails quote = clients.shippingQuote(quoteIds.get(group.sellerId));
      SellerPickupAddress warehouse = clients.sellerPickupAddress(group.sellerId, group.warehouseId);
      if (warehouse == null) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Seller warehouse is unavailable.");
      validateQuote(quote, address, group, warehouse);

      UUID sellerOrderId = UUID.nameUUIDFromBytes((masterOrderId + ":seller:" + group.sellerId).getBytes(StandardCharsets.UTF_8));
      OrderEntity order = new OrderEntity();
      order.setId(sellerOrderId);
      order.setMasterOrderId(masterOrderId);
      order.setCustomerId(customerId);
      order.setCustomerEmail(customerEmail);
      order.setStatus("PROCESSING");
      order.setSubtotal(group.subtotal());
      order.setShippingFee(quote.amount());
      order.setShippingProvider(quote.provider());
      order.setShippingQuoteId(quote.id());
      order.setCurrency(currency);
      order.setIdempotencyKey(UUID.nameUUIDFromBytes((masterOrderId + ":idempotency:" + group.sellerId).getBytes(StandardCharsets.UTF_8)).toString());
      copyAddress(order, address);
      for (PreparedItem prepared : group.items.values()) {
        OrderItemEntity item = new OrderItemEntity();
        item.setId(UUID.nameUUIDFromBytes((sellerOrderId + ":item:" + prepared.sku.id()).getBytes(StandardCharsets.UTF_8)));
        item.setOrder(order);
        item.setSkuId(prepared.sku.id());
        item.setListingId(prepared.listing.id());
        item.setSellerId(group.sellerId);
        item.setInventoryId(prepared.inventory.id());
        item.setReservationId(null);
        item.setQuantity(prepared.quantity);
        item.setUnitPrice(prepared.sku.price());
        item.setCurrency(prepared.sku.currency());
        item.setSkuLabel(prepared.sku.sellerSku());
        order.getItems().add(item);
      }
      sellerOrders.add(order);
      masterSubtotal = masterSubtotal.add(group.subtotal());
    }
    long shippingTotal = sellerOrders.stream().mapToLong(OrderEntity::getShippingFee).sum();
    master.setSubtotal(masterSubtotal);
    master.setShippingTotal(shippingTotal);
    master.setTotalAmount(masterSubtotal.add(BigDecimal.valueOf(shippingTotal)));

    SagaInstanceEntity saga = new SagaInstanceEntity();
    UUID sagaId = UUID.nameUUIDFromBytes((masterOrderId + ":checkout-saga").getBytes(StandardCharsets.UTF_8));
    saga.setId(sagaId);
    saga.setMasterOrderId(masterOrderId);
    saga.setStatus(SagaStatus.RUNNING.name());
    saga.setCurrentStep("RESERVE_INVENTORY");
    saga.setStartedAt(now);

    masterOrders.saveAndFlush(master);
    orders.saveAllAndFlush(sellerOrders);
    sagas.saveAndFlush(saga);

    List<SagaStepEntity> sagaSteps = new ArrayList<>();
    for (OrderEntity sellerOrder : sellerOrders) {
      for (OrderItemEntity item : sellerOrder.getItems()) {
        String stepKey = sellerOrder.getId() + ":" + item.getSkuId();
        UUID commandId = UUID.nameUUIDFromBytes((sagaId + ":reserve:" + stepKey).getBytes(StandardCharsets.UTF_8));
        SagaStepEntity step = new SagaStepEntity();
        step.setId(UUID.nameUUIDFromBytes((sagaId + ":step:" + stepKey).getBytes(StandardCharsets.UTF_8)));
        step.setSagaId(sagaId);
        step.setStepKey(stepKey);
        step.setStepType(SagaStepType.RESERVE_INVENTORY.name());
        step.setSellerOrderId(sellerOrder.getId());
        step.setSkuId(item.getSkuId());
        step.setQuantity(item.getQuantity());
        step.setStatus(SagaStepStatus.COMMAND_QUEUED.name());
        step.setCommandId(commandId);
        sagaSteps.add(step);

        Map<String, Object> command = new LinkedHashMap<>();
        command.put("commandId", commandId);
        command.put("sagaId", sagaId);
        command.put("masterOrderId", masterOrderId);
        command.put("sellerOrderId", sellerOrder.getId());
        command.put("inventoryId", item.getInventoryId());
        command.put("skuId", item.getSkuId());
        command.put("quantity", item.getQuantity());
        command.put("idempotencyKey", "saga-reserve:" + commandId);
        command.put("expiresAt", expiresAt);
        enqueueCommand(sellerOrder.getId(), commandId, command);
      }
    }
    steps.saveAllAndFlush(sagaSteps);

    return response(master);
  }

  @Transactional
  public CheckoutDtos.Response cancel(UUID masterOrderId) {
    UUID customerId = callerId();
    sagaResults.cancelCheckout(masterOrderId, customerId);
    MasterOrderEntity master = masterOrders.findById(masterOrderId)
        .filter(value -> value.getCustomerId().equals(customerId))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Checkout not found."));
    return response(master);
  }

  @Transactional(readOnly = true)
  public CheckoutDtos.Response get(UUID masterOrderId) {
    UUID customerId = callerId();
    MasterOrderEntity master = masterOrders.findById(masterOrderId)
        .filter(value -> value.getCustomerId().equals(customerId))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Checkout not found."));
    return response(master);
  }

  private CheckoutDtos.Response response(MasterOrderEntity master) {
    List<CheckoutDtos.SellerOrderSummary> summaries = orders.findAllByMasterOrderIdOrderByCreatedAtAsc(master.getId())
        .stream().map(order -> new CheckoutDtos.SellerOrderSummary(order.getId(),
            order.getItems().isEmpty() ? null : order.getItems().get(0).getSellerId(),
            order.getStatus(), order.getSubtotal(), order.getShippingFee(), order.getCurrency())).toList();
    return new CheckoutDtos.Response(master.getId(), master.getStatus(), master.getSubtotal(),
        master.getShippingTotal(), master.getTotalAmount(), master.getCurrency(), summaries, master.getCreatedAt(), master.getUpdatedAt());
  }

  private void enqueueCommand(UUID aggregateId, UUID commandId, Map<String, Object> command) {
    try {
      EventEnvelope<Map<String, Object>> envelope = EventEnvelope.of(
          RESERVE_TOPIC, "order-service", "CHECKOUT_SAGA", aggregateId, command);
      String payload = json.writeValueAsString(envelope);
      jdbc.update("INSERT INTO order_outbox (aggregate_id,event_type,event_key,payload,created_at) VALUES (?,?,?,?,?)",
          uuidBytes(aggregateId), "InventoryReserveCommand", RESERVE_TOPIC, payload, Instant.now());
    } catch (Exception ex) {
      throw new IllegalStateException("Could not persist inventory reservation command " + commandId, ex);
    }
  }

  private void validateQuote(ShippingQuoteDetails quote, Address address, SellerGroup group, SellerPickupAddress warehouse) {
    if (quote == null || !quote.deliveryAvailable() || quote.expiresAt() == null || !quote.expiresAt().isAfter(Instant.now())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "A seller shipping quote is unavailable or expired.");
    }
    if (!"GHN".equals(quote.provider()) || !"VND".equals(quote.currency()) || quote.request() == null
        || !"GHN".equals(quote.request().provider())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Seller shipping quote is not compatible with checkout.");
    }
    String pickupProvince = warehouse.city() == null ? warehouse.region() : warehouse.city();
    String destinationProvince = address.city() == null ? address.region() : address.city();
    long minimumWeight = group.items.values().stream().mapToLong(item -> item.quantity).sum() * 500L;
    long declaredValue = group.subtotal().setScale(0, java.math.RoundingMode.CEILING).longValueExact();
    if (group.items.values().stream().mapToLong(item -> item.quantity).sum() > 60
        || quote.request().weightGrams() < minimumWeight
        || !Objects.equals(quote.request().declaredValueVnd(), declaredValue)
        || !Objects.equals(quote.request().pickupProvince(), pickupProvince)
        || !Objects.equals(quote.request().pickupDistrict(), warehouse.district())
        || !Objects.equals(quote.request().pickupWard(), warehouse.ward())
        || !Objects.equals(quote.request().pickupAddress(), addressLine(warehouse.addressLine1(), warehouse.addressLine2()))
        || !Objects.equals(quote.request().destinationProvince(), destinationProvince)
        || !Objects.equals(quote.request().destinationDistrict(), address.district())
        || !Objects.equals(quote.request().destinationWard(), address.ward())
        || !Objects.equals(quote.request().destinationAddress(), addressLine(address.addressLine1(), address.addressLine2()))) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Seller shipping quote no longer matches this seller warehouse, destination, or order value.");
    }
  }

  private void validateAddress(Address address) {
    if (blank(address.city()) || blank(address.addressLine1()) || blank(address.recipientName())
        || blank(address.recipientPhoneE164()) || blank(address.district()) || blank(address.ward())) {
      throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Delivery address is missing required snapshot fields.");
    }
  }

  private void copyAddress(OrderEntity order, Address address) {
    order.setAddressId(address.id());
    order.setRecipientName(address.recipientName());
    order.setRecipientPhone(address.recipientPhoneE164());
    order.setCountryCode(address.countryCode() == null ? "VN" : address.countryCode());
    order.setPostalCode(address.postalCode());
    order.setRegion(address.region());
    order.setCity(address.city());
    order.setDistrict(address.district());
    order.setWard(address.ward());
    order.setAddressLine1(address.addressLine1());
    order.setAddressLine2(address.addressLine2());
  }

  private String addressLine(String line1, String line2) {
    return blank(line2) ? line1 : line1 + ", " + line2;
  }
  private boolean blank(String value) { return value == null || value.isBlank(); }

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
      return blank(email) ? null : email.trim();
    }
    return null;
  }
  private byte[] uuidBytes(UUID id) {
    return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
  }

  private static final class SellerGroup {
    private final UUID sellerId;
    private final Map<UUID, PreparedItem> items = new TreeMap<>();
    private UUID warehouseId;
    private SellerGroup(UUID sellerId) { this.sellerId = sellerId; }
    private void add(Sku sku, Listing listing, Inventory inventory, long quantity) {
      if (warehouseId == null) warehouseId = sku.warehouseAddressId();
      else if (!warehouseId.equals(sku.warehouseAddressId())) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A seller order cannot combine SKUs from different warehouses.");
      }
      PreparedItem existing = items.get(sku.id());
      items.put(sku.id(), new PreparedItem(sku, listing, inventory,
          quantity + (existing == null ? 0 : existing.quantity)));
    }
    private BigDecimal subtotal() {
      return items.values().stream().map(item -> item.sku.price().multiply(BigDecimal.valueOf(item.quantity)))
          .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
  }
  private record PreparedItem(Sku sku, Listing listing, Inventory inventory, long quantity) {}
}
