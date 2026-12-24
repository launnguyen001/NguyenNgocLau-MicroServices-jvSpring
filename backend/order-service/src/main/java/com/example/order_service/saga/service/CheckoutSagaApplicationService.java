package com.example.order_service.saga.service;

import com.example.order_service.client.CheckoutClients;
import com.example.order_service.client.CheckoutClients.*;
import com.example.order_service.dto.CheckoutDtos;
import com.example.order_service.dto.OrderDtos;
import com.example.order_service.entity.MasterOrderEntity;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.entity.OrderItemEntity;
import com.example.order_service.repository.MasterOrderRepository;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.saga.entity.SagaInstanceEntity;
import com.example.order_service.saga.entity.SagaStepEntity;
import com.example.order_service.saga.model.SagaStatus;
import com.example.order_service.saga.model.SagaStepStatus;
import com.example.order_service.saga.model.SagaStepType;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CheckoutSagaApplicationService {
  private static final String RESERVE_TOPIC = "inventory.reserve.command.v1";
  private static final String SOURCE_NORMAL = "NORMAL";
  private static final String SOURCE_FLASH_SALE = "FLASH_SALE";

  private final MasterOrderRepository masterOrders;
  private final OrderRepository orders;
  private final CheckoutClients clients;
  private final CheckoutSagaResultService sagaResults;
  private final CheckoutSagaPersistenceService persistence;

  public CheckoutSagaApplicationService(MasterOrderRepository masterOrders, OrderRepository orders,
      CheckoutClients clients, CheckoutSagaResultService sagaResults, CheckoutSagaPersistenceService persistence) {
    this.masterOrders = masterOrders;
    this.orders = orders;
    this.clients = clients;
    this.sagaResults = sagaResults;
    this.persistence = persistence;
  }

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

    // Merge by (skuId, flashSaleLineId): multiple Flash Sale lines of the same SKU are allowed,
    // while repeated normal SKUs and repeated quantities of the same Flash Sale line collapse.
    Map<LineKey, Long> quantities = new TreeMap<>();
    for (var line : request.items()) {
      if (line.quantity() <= 0) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Item quantity must be positive.");
      }
      quantities.merge(new LineKey(line.skuId(), line.flashSaleLineId()), line.quantity(), Math::addExact);
    }
    if (quantities.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Checkout has no items.");

    UUID masterOrderId = UUID.nameUUIDFromBytes((customerId + ":checkout:" + idempotencyKey).getBytes(StandardCharsets.UTF_8));
    Map<UUID, SellerGroup> groups = new TreeMap<>();
    String currency = null;
    for (var line : quantities.entrySet()) {
      UUID skuId = line.getKey().skuId();
      UUID flashSaleLineId = line.getKey().flashSaleLineId();
      Sku sku = clients.sku(skuId);
      if (sku == null || !"ACTIVE".equals(sku.skuStatus())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "SKU is not active: " + skuId);
      }
      Listing listing = clients.listing(sku.listingId());
      if (listing == null || !"APPROVED".equals(listing.listingStatus())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Listing is not available for SKU: " + skuId);
      }
      Product product = clients.product(listing.productId());
      if (product == null || !listing.productId().equals(product.id())) {
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Product Service returned invalid product details for checkout.");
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

      String sourceOrder = flashSaleLineId == null ? SOURCE_NORMAL : SOURCE_FLASH_SALE;
      Inventory inventory;
      BigDecimal unitPrice = sku.price();
      UUID campaignId = null;
      if (flashSaleLineId != null) {
        // Server-side validation: campaign ACTIVE, line APPROVED, SKU/seller match and line allocation >= quantity.
        FlashSaleLineValidation validated = clients.validateFlashSaleLine(
            flashSaleLineId, sku.id(), listing.sellerId(), line.getValue());
        if (validated == null || !validated.active() || !skuId.equals(validated.skuId())
            || !listing.sellerId().equals(validated.sellerId())
            || !sku.currency().equals(validated.currency())
            || validated.inventoryId() == null || validated.campaignId() == null
            || validated.salePrice() == null || validated.salePrice().signum() <= 0
            || validated.availableQuantity() < line.getValue()) {
          throw new ResponseStatusException(HttpStatus.CONFLICT,
              "Flash Sale line is not available for this checkout: " + flashSaleLineId);
        }
        inventory = new Inventory(validated.inventoryId(), sku.id(), validated.availableQuantity(), 0);
        unitPrice = validated.salePrice();
        campaignId = validated.campaignId();
      } else {
        inventory = clients.inventoryForSku(sku.id());
      }
      SellerGroup group = groups.computeIfAbsent(listing.sellerId(), SellerGroup::new);
      group.add(sku, listing, product, inventory, sourceOrder, flashSaleLineId, campaignId, unitPrice, line.getValue());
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
      order.setPickupAddressId(warehouse.id());
      order.setCurrency(currency);
      order.setIdempotencyKey(UUID.nameUUIDFromBytes((masterOrderId + ":idempotency:" + group.sellerId).getBytes(StandardCharsets.UTF_8)).toString());
      order.setSourceOrder(group.items.values().stream().anyMatch(i -> SOURCE_FLASH_SALE.equals(i.sourceOrder))
          ? SOURCE_FLASH_SALE : SOURCE_NORMAL);
      copyAddress(order, address);
      for (PreparedItem prepared : group.items.values()) {
        OrderItemEntity item = new OrderItemEntity();
        item.setId(UUID.nameUUIDFromBytes(itemIdKey(sellerOrderId, prepared.sku.id(), prepared.flashSaleLineId).getBytes(StandardCharsets.UTF_8)));
        item.setOrder(order);
        item.setSkuId(prepared.sku.id());
        item.setListingId(prepared.listing.id());
        item.setProductId(prepared.product.id());
        item.setBrandId(prepared.product.brandId());
        item.setCategoryId(prepared.product.categoryId());
        item.setSellerId(group.sellerId);
        item.setInventoryId(prepared.inventory.id());
        item.setReservationId(null);
        item.setQuantity(prepared.quantity);
        item.setUnitPrice(prepared.unitPrice);
        item.setCurrency(prepared.sku.currency());
        item.setSkuLabel(prepared.sku.sellerSku());
        item.setFlashSaleCampaignId(prepared.campaignId);
        item.setFlashSaleLineId(prepared.flashSaleLineId);
        item.setFlashSaleSalePrice(SOURCE_FLASH_SALE.equals(prepared.sourceOrder) ? prepared.unitPrice : null);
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

    // Build the complete checkout command set before opening the persistence transaction.
    // Master Order, Seller Orders (including cascaded Order Items), history, Saga state,
    // Saga steps, and reserve Outbox rows are committed atomically by persist().
    List<SagaStepEntity> sagaSteps = new ArrayList<>();
    List<CheckoutSagaPersistenceService.PendingCommand> commands = new ArrayList<>();
    for (OrderEntity sellerOrder : sellerOrders) {
      for (OrderItemEntity item : sellerOrder.getItems()) {
        String stepKey = stepKey(sellerOrder.getId(), item.getSkuId(), item.getFlashSaleLineId());
        UUID commandId = UUID.nameUUIDFromBytes((sagaId + ":reserve:" + stepKey).getBytes(StandardCharsets.UTF_8));
        SagaStepEntity step = new SagaStepEntity();
        step.setId(UUID.nameUUIDFromBytes((sagaId + ":step:" + stepKey).getBytes(StandardCharsets.UTF_8)));
        step.setSagaId(sagaId);
        step.setStepKey(stepKey);
        step.setStepType(SagaStepType.RESERVE_INVENTORY.name());
        step.setSellerOrderId(sellerOrder.getId());
        step.setSkuId(item.getSkuId());
        step.setSourceOrder(item.getFlashSaleLineId() == null ? SOURCE_NORMAL : SOURCE_FLASH_SALE);
        step.setFlashSaleLineId(item.getFlashSaleLineId());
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
        command.put("sourceOrder", step.getSourceOrder());
        command.put("flashSaleLineId", step.getFlashSaleLineId());
        commands.add(new CheckoutSagaPersistenceService.PendingCommand(sellerOrder.getId(), commandId, command));
      }
    }
    try {
      persistence.persist(master, sellerOrders, saga, sagaSteps, commands);
    } catch (org.springframework.dao.DataIntegrityViolationException ex) {
      var concurrent = masterOrders.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
      if (concurrent.isPresent()) return response(concurrent.get());
      throw ex;
    }

    return response(master);
  }

  /** Compatibility adapter for the older single-seller order request; creation still uses the checkout Saga. */
  public CheckoutDtos.Response createLegacy(OrderDtos.CreateRequest request, String idempotencyKey) {
    if (request.shippingQuoteId() == null || request.shipping() == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "shippingQuoteId and shipping details are required for the legacy order request.");
    }
    if (request.flashSaleLineId() != null && request.items().size() != 1) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Top-level flashSaleLineId can only be used with one item; use line-level IDs for multiple Flash Sale items.");
    }
    if (request.sourceOrder() != null && !request.sourceOrder().isBlank()
        && !SOURCE_NORMAL.equalsIgnoreCase(request.sourceOrder().trim())
        && !SOURCE_FLASH_SALE.equalsIgnoreCase(request.sourceOrder().trim())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sourceOrder must be NORMAL or FLASH_SALE.");
    }

    UUID sellerId = null;
    List<CheckoutDtos.LineRequest> lines = new ArrayList<>();
    boolean hasFlashSaleLine = false;
    boolean allItemsAreFlashSale = true;
    for (OrderDtos.LineRequest item : request.items()) {
      UUID lineId = item.flashSaleLineId() == null ? request.flashSaleLineId() : item.flashSaleLineId();
      hasFlashSaleLine |= lineId != null;
      allItemsAreFlashSale &= lineId != null;
      Sku sku = clients.sku(item.skuId());
      if (sku == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU not found: " + item.skuId());
      Listing listing = clients.listing(sku.listingId());
      if (listing == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found for SKU: " + item.skuId());
      if (sellerId != null && !sellerId.equals(listing.sellerId())) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "The legacy order request accepts one seller only; use /api/v1/checkouts with one quote per seller.");
      }
      sellerId = listing.sellerId();
      lines.add(new CheckoutDtos.LineRequest(item.skuId(), item.quantity(), lineId));
    }
    if (SOURCE_FLASH_SALE.equalsIgnoreCase(request.sourceOrder() == null ? "" : request.sourceOrder().trim())
        && !allItemsAreFlashSale) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "FLASH_SALE sourceOrder requires flashSaleLineId on every item.");
    }
    if (SOURCE_NORMAL.equalsIgnoreCase(request.sourceOrder() == null ? "" : request.sourceOrder().trim())
        && hasFlashSaleLine) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "A request marked NORMAL cannot contain Flash Sale lines.");
    }
    return create(new CheckoutDtos.CreateRequest(request.addressId(), lines,
        List.of(new CheckoutDtos.SellerShippingQuote(sellerId, request.shippingQuoteId()))), idempotencyKey);
  }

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

  private String itemIdKey(UUID sellerOrderId, UUID skuId, UUID flashSaleLineId) {
    String base = sellerOrderId + ":item:" + skuId;
    return flashSaleLineId == null ? base : base + ":flash-sale-line:" + flashSaleLineId;
  }

  private String stepKey(UUID sellerOrderId, UUID skuId, UUID flashSaleLineId) {
    String base = sellerOrderId + ":" + skuId;
    return flashSaleLineId == null ? base : base + ":flash-sale-line:" + flashSaleLineId;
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
      return blank(email) ? null : email.trim();
    }
    return null;
  }


  private static final class SellerGroup {
    private final UUID sellerId;
    private final Map<LineKey, PreparedItem> items = new TreeMap<>();
    private UUID warehouseId;
    private SellerGroup(UUID sellerId) { this.sellerId = sellerId; }
    private void add(Sku sku, Listing listing, Product product, Inventory inventory,
        String sourceOrder, UUID flashSaleLineId, UUID campaignId, BigDecimal unitPrice, long quantity) {
      if (warehouseId == null) warehouseId = sku.warehouseAddressId();
      else if (!warehouseId.equals(sku.warehouseAddressId())) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A seller order cannot combine SKUs from different warehouses.");
      }
      LineKey key = new LineKey(sku.id(), flashSaleLineId);
      PreparedItem existing = items.get(key);
      if (existing != null && (!existing.inventory.id().equals(inventory.id())
          || !existing.unitPrice.equals(unitPrice) || !existing.sourceOrder.equals(sourceOrder))) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
            "Repeated checkout lines resolved to inconsistent product or inventory data.");
      }
      items.put(key, new PreparedItem(sku, listing, product, inventory, sourceOrder,
          flashSaleLineId, campaignId, unitPrice,
          Math.addExact(quantity, existing == null ? 0 : existing.quantity)));
    }
    private BigDecimal subtotal() {
      return items.values().stream().map(item -> item.unitPrice.multiply(BigDecimal.valueOf(item.quantity)))
          .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
  }
  private record LineKey(UUID skuId, UUID flashSaleLineId) implements Comparable<LineKey> {
    @Override public int compareTo(LineKey other) {
      int bySku = skuId.compareTo(other.skuId);
      if (bySku != 0) return bySku;
      if (flashSaleLineId == null) return other.flashSaleLineId == null ? 0 : -1;
      return other.flashSaleLineId == null ? 1 : flashSaleLineId.compareTo(other.flashSaleLineId);
    }
  }
  private record PreparedItem(Sku sku, Listing listing, Product product, Inventory inventory,
      String sourceOrder, UUID flashSaleLineId, UUID campaignId, BigDecimal unitPrice, long quantity) {}
}
