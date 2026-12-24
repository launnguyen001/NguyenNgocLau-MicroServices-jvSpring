package com.example.order_service.client;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import com.example.order_service.dto.OrderDtos;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CheckoutClients {
  private final RestClient product;
  private final RestClient user;
  private final RestClient shipping;
  private final String inventoryToken;
  private final String internalToken;

  public CheckoutClients(RestClient.Builder builder,
      @Value("${services.product-service.base-url}") String productUrl,
      @Value("${services.product-service.inventory-token:}") String inventoryToken,
      @Value("${services.user-service.base-url}") String userUrl,
      @Value("${services.shipping-service.base-url}") String shippingUrl,
      @Value("${services.internal.token:}") String internalToken) {
    this.product = builder.clone().baseUrl(productUrl).build();
    this.user = builder.clone().baseUrl(userUrl).build();
    this.shipping = builder.clone().baseUrl(shippingUrl).build();
    this.inventoryToken = inventoryToken;
    this.internalToken = internalToken;
  }

  public Sku sku(UUID id) { return get(product, "/api/v1/skus/{id}", Sku.class, id); }
  public Listing listing(UUID id) { return get(product, "/api/v1/listings/{id}", Listing.class, id); }
  public Product product(UUID id) { return get(product, "/api/v1/products/{id}", Product.class, id); }
  public boolean isActiveSellerMember(UUID sellerId, UUID userId) {
    Boolean active = callerGet(user, "/api/v1/sellers/{sellerId}/members/{userId}/active", Boolean.class, sellerId, userId);
    return Boolean.TRUE.equals(active);
  }
  public boolean hasSellerPermission(UUID sellerId, UUID userId, String permissionCode) {
    Boolean allowed = callerGet(user,
      "/api/v1/sellers/{sellerId}/members/{userId}/permissions/{permissionCode}",
      Boolean.class, sellerId, userId, permissionCode);
    return Boolean.TRUE.equals(allowed);
  }
  public Reservation reservation(UUID reservationId) {
    requireInventoryToken();
    try { return product.get().uri("/api/v1/inventory-reservations/{id}", reservationId)
      .headers(h -> h.setBearerAuth(inventoryToken)).retrieve().body(Reservation.class); }
    catch (RestClientResponseException ex) { throw upstream(ex); }
    catch (RestClientException ex) { throw unavailable("Product inventory reservation", ex); }
  }
  public SellerPickupAddress sellerPickupAddress(UUID sellerId) {
    return callerGet(user, "/api/v1/sellers/{sellerId}/addresses/pickup", SellerPickupAddress.class, sellerId);
  }
  public SellerPickupAddress sellerPickupAddress(UUID sellerId, UUID addressId) {
    return callerGet(user, "/api/v1/sellers/{sellerId}/addresses/pickup?addressId={addressId}",
      SellerPickupAddress.class, sellerId, addressId);
  }
  public Address address(UUID addressId) {
    return callerGet(user, "/api/v1/me/addresses/{id}", Address.class, addressId);
  }
  public boolean cancelShipment(UUID orderId, UUID customerId) {
    if (internalToken == null || internalToken.isBlank())
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "INTERNAL_SERVICE_TOKEN is required for shipment cancellation.");
    try {
      var result = shipping.post().uri("/api/v1/shipments/orders/{id}/cancel", orderId)
        .header("X-Internal-Service-Token", internalToken).body(Map.of("customerId", customerId))
        .retrieve().body(ShipmentCancellation.class);
      return result != null && result.cancelled();
    } catch (RestClientResponseException ex) { throw upstream(ex); }
      catch (RestClientException ex) { throw unavailable("Shipping Service", ex); }
  }

  public boolean shipmentPickedUp(UUID orderId) {
    String token=currentToken();
    try { var result=shipping.get().uri("/api/v1/shipments/orders/{id}/picked-up",orderId)
      .headers(h->h.setBearerAuth(token)).retrieve().body(PickupStatus.class); return result!=null&&result.pickedUp(); }
    catch(RestClientResponseException ex){throw upstream(ex);}
    catch(RestClientException ex){throw unavailable("Shipping Service",ex);}
  }

  public ShippingQuoteDetails shippingQuote(UUID quoteId) {
    return callerGet(shipping, "/api/v1/shipping/quotes/{id}", ShippingQuoteDetails.class, quoteId);
  }

  public Inventory inventoryForSku(UUID skuId) {
    requireInventoryToken();
    try {
      Inventory inventory = product.get().uri("/api/v1/inventories/by-sku/{skuId}", skuId)
        .headers(h -> h.setBearerAuth(inventoryToken)).retrieve().body(Inventory.class);
      if (inventory != null) return inventory;
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory service returned an empty response");
    } catch (RestClientResponseException ex) { throw upstream(ex); }
      catch (RestClientException ex) { throw unavailable("Product inventory", ex); }
  }

  public Reservation reserve(Inventory inventory, UUID orderId, long quantity, String key) {
    requireInventoryToken();
    var body = Map.of("inventoryId", inventory.id(), "orderId", orderId,
        "quantity", quantity, "idempotencyKey", key);
    try {
      var response = product.post().uri("/api/v1/inventory-reservations")
          .headers(h -> h.setBearerAuth(inventoryToken)).body(body).retrieve()
          .body(Reservation.class);
      return response;
    } catch (RestClientResponseException ex) { throw upstream(ex); }
      catch (RestClientException ex) { throw unavailable("Product inventory reservation", ex); }
  }

  /** Server-side Flash Sale line validation: authoritative price, pool and campaign state. */
  public FlashSaleLineValidation validateFlashSaleLine(UUID lineId, UUID skuId, UUID sellerId, long quantity) {
    requireInventoryToken();
    var body = Map.of("lineId", lineId, "skuId", skuId, "sellerId", sellerId, "quantity", quantity);
    try {
      FlashSaleLineValidation result = product.post().uri("/api/v1/flash-sale/lines/validate")
        .headers(h -> h.setBearerAuth(inventoryToken)).body(body).retrieve()
        .body(FlashSaleLineValidation.class);
      if (result == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
        "Flash Sale line validation returned an empty response.");
      return result;
    } catch (RestClientResponseException ex) { throw upstream(ex); }
      catch (RestClientException ex) { throw unavailable("Flash Sale line validation", ex); }
  }

  public FlashSaleLine flashSaleLine(UUID lineId) {
    requireInventoryToken();
    try {
      FlashSaleLine result = product.get().uri("/api/v1/flash-sale/lines/{id}", lineId)
          .headers(h -> h.setBearerAuth(inventoryToken)).retrieve().body(FlashSaleLine.class);
      if (result == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
          "Flash Sale line lookup returned an empty response.");
      return result;
    } catch (RestClientResponseException ex) { throw upstream(ex); }
      catch (RestClientException ex) { throw unavailable("Flash Sale line lookup", ex); }
  }

  public void release(UUID reservationId) {
    requireInventoryToken();
    try { product.post().uri("/api/v1/inventory-reservations/{id}/release", reservationId)
      .headers(h -> h.setBearerAuth(inventoryToken)).retrieve().toBodilessEntity(); }
    catch (RestClientException ex) { throw unavailable("Product inventory release", ex); }
  }


  public void restock(UUID inventoryId, long quantity, String key) {
    restock(inventoryId, quantity, key, "Order cancelled before carrier pickup");
  }

  public void restock(UUID inventoryId, long quantity, String key, String reason) {
    requireInventoryToken();
    var body = Map.of("onHandDelta", quantity, "reason", reason, "idempotencyKey", key);
    try { product.post().uri("/api/v1/inventories/{id}/adjustments", inventoryId)
      .headers(h -> h.setBearerAuth(inventoryToken)).body(body).retrieve().toBodilessEntity(); }
    catch (RestClientResponseException ex) { throw upstream(ex); }
    catch (RestClientException ex) { throw unavailable("Product inventory restock", ex); }
  }

  private void requireInventoryToken() {
    if (inventoryToken == null || inventoryToken.isBlank())
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
        "Order Service requires PRODUCT_INVENTORY_SERVICE_TOKEN to reserve stock safely.");
  }
  private <T> T callerGet(RestClient client, String uri, Class<T> type, Object... args) {
    String token = currentToken();
    try { return client.get().uri(uri, args).headers(h -> h.setBearerAuth(token)).retrieve().body(type); }
    catch (RestClientResponseException ex) { throw upstream(ex); }
    catch (RestClientException ex) { throw unavailable("User Service", ex); }
  }
  private <T> T get(RestClient client, String uri, Class<T> type, Object... args) {
    try { return client.get().uri(uri, args).retrieve().body(type); }
    catch (RestClientResponseException ex) { throw upstream(ex); }
    catch (RestClientException ex) { throw unavailable("Product Service", ex); }
  }
  private String currentToken() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth instanceof JwtAuthenticationToken jwt) return jwt.getToken().getTokenValue();
    throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user token is required.");
  }
  private ResponseStatusException upstream(RestClientResponseException ex) {
    HttpStatus status = switch (ex.getStatusCode().value()) {
      case 400 -> HttpStatus.BAD_REQUEST;
      case 401 -> HttpStatus.UNAUTHORIZED;
      case 403 -> HttpStatus.FORBIDDEN;
      case 404 -> HttpStatus.NOT_FOUND;
      case 409, 410 -> HttpStatus.CONFLICT;
      case 422 -> HttpStatus.UNPROCESSABLE_CONTENT;
      default -> HttpStatus.BAD_GATEWAY;
    };
    return new ResponseStatusException(status, "Upstream service rejected checkout (HTTP " + ex.getStatusCode().value() + ").", ex);
  }
  private ResponseStatusException unavailable(String name, Exception ex) {
    return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, name + " is unavailable.", ex);
  }

  public record Sku(UUID id, UUID listingId, String sellerSku, BigDecimal price, String currency, String skuStatus, UUID warehouseAddressId) {}
  public record Listing(UUID id, UUID productId, UUID sellerId, String title, String listingStatus) {}
  public record Product(UUID id, UUID brandId, UUID categoryId, String name, String slug) {}
  public record Inventory(UUID id, UUID skuId, long availableQuantity, long version) {}
  public record Reservation(UUID id, UUID inventoryId, UUID orderId, long quantity, String reservationStatus, Instant committedAt, Instant releasedAt) {}
  public record SellerPickupAddress(UUID id, UUID sellerId, String addressType, String countryCode, String postalCode, String region, String city, String district, String ward, String addressLine1, String addressLine2) {}
  public record Address(UUID id, UUID userId, String recipientName, String recipientPhoneE164, String countryCode,
    String postalCode, String region, String city, String district, String ward, String addressLine1, String addressLine2) {}
  public record PickupStatus(boolean pickedUp) {}
  public record ShipmentCancellation(boolean cancelled) {}
  public record FlashSaleLineValidation(UUID campaignId, UUID lineId, UUID inventoryId,
      UUID skuId, UUID sellerId, BigDecimal salePrice, String currency,
      long availableQuantity, boolean active) {}
  public record FlashSaleLine(UUID id, UUID flashSaleId, String campaignStatus, UUID sellerId,
      UUID skuId, UUID inventoryId, long registeredQuantity, BigDecimal salePrice,
      String currency, String status, long allocatedQuantity, Instant approvedAt, Instant createdAt) {}
  public record ShippingQuoteDetails(UUID id, String provider, long amount, String currency,
    boolean deliveryAvailable, Instant expiresAt, OrderDtos.ShippingRequest request) {}
}
