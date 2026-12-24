package com.example.order_service.service;
import com.example.order_service.client.CheckoutClients;
import com.example.order_service.dto.CartDtos;
import com.example.order_service.entity.CartItemEntity;
import com.example.order_service.repository.CartItemRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CartService {
  private static final UUID NORMAL_LINE_KEY = new UUID(0L, 0L);
  private final CartItemRepository items;
  private final CheckoutClients clients;

  public CartService(CartItemRepository items, CheckoutClients clients) {
    this.items = items;
    this.clients = clients;
  }

  @Transactional
  public CartDtos.Cart view() {
    return viewFor(callerId());
  }

  @Transactional
  public CartDtos.Cart add(CartDtos.AddItemRequest request) {
    UUID customerId = callerId();
    CheckoutClients.Sku sku = clients.sku(request.skuId());
    if (!"ACTIVE".equals(sku.skuStatus()))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "SKU is not active: " + sku.id());
    CheckoutClients.Listing listing = clients.listing(sku.listingId());
    if (!"APPROVED".equals(listing.listingStatus()))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Listing is not available: " + listing.id());

    UUID lineKey = request.flashSaleLineId() == null ? NORMAL_LINE_KEY : request.flashSaleLineId();
    CartItemEntity item = items.findByCustomerIdAndSkuIdAndFlashSaleLineKey(
        customerId, request.skuId(), lineKey).orElseGet(() -> {
      CartItemEntity created = new CartItemEntity();
      created.setId(UUID.randomUUID());
      created.setCustomerId(customerId);
      created.setSkuId(request.skuId());
      created.setFlashSaleLineId(request.flashSaleLineId());
      created.setQuantity(0);
      return created;
    });
    long next = Math.min(99L, item.getQuantity() + request.quantity());
    if (request.flashSaleLineId() != null) {
      CheckoutClients.FlashSaleLineValidation flash = clients.validateFlashSaleLine(
          request.flashSaleLineId(), sku.id(), listing.sellerId(), next);
      if (!flash.active() || !request.skuId().equals(flash.skuId())
          || !listing.sellerId().equals(flash.sellerId())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Flash Sale line is not available for this SKU.");
      }
    }
    item.setQuantity(next);
    items.save(item);
    return viewFor(customerId);
  }

  @Transactional
  public CartDtos.Cart update(UUID skuId, CartDtos.UpdateItemRequest request) {
    UUID customerId = callerId();
    CartItemEntity item = items.findByCustomerIdAndSkuIdAndFlashSaleLineKey(customerId, skuId, NORMAL_LINE_KEY)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cart item not found."));
    item.setQuantity(request.quantity());
    items.save(item);
    return viewFor(customerId);
  }

  @Transactional
  public CartDtos.Cart updateLine(UUID itemId, CartDtos.UpdateItemRequest request) {
    UUID customerId = callerId();
    CartItemEntity item = items.findByCustomerIdAndId(customerId, itemId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cart item not found."));
    if (item.getFlashSaleLineId() != null) {
      CheckoutClients.Sku sku = clients.sku(item.getSkuId());
      if (sku == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Flash Sale SKU is no longer available.");
      CheckoutClients.Listing listing = clients.listing(sku.listingId());
      clients.validateFlashSaleLine(item.getFlashSaleLineId(), item.getSkuId(), listing.sellerId(), request.quantity());
    }
    item.setQuantity(request.quantity());
    items.save(item);
    return viewFor(customerId);
  }

  @Transactional
  public CartDtos.Cart remove(UUID skuId) {
    UUID customerId = callerId();
    items.deleteByCustomerIdAndSkuId(customerId, skuId);
    return viewFor(customerId);
  }

  @Transactional
  public CartDtos.Cart removeLine(UUID itemId) {
    UUID customerId = callerId();
    items.deleteByCustomerIdAndId(customerId, itemId);
    return viewFor(customerId);
  }

  @Transactional
  public CartDtos.Cart clear() {
    UUID customerId = callerId();
    items.deleteByCustomerId(customerId);
    return emptyCart();
  }

  @Transactional
  public void removeOrderedSkus(UUID customerId, Collection<UUID> skuIds) {
    if (skuIds == null || skuIds.isEmpty()) return;
    items.deleteByCustomerIdAndSkuIdIn(customerId, skuIds);
  }

  private CartDtos.Cart viewFor(UUID customerId) {
    List<CartItemEntity> stored = items.findByCustomerIdOrderByCreatedAtAsc(customerId);
    List<CartDtos.Item> visible = new ArrayList<>();
    List<CartItemEntity> stale = new ArrayList<>();
    for (CartItemEntity item : stored) {
      CheckoutClients.Sku sku;
      try {
        sku = clients.sku(item.getSkuId());
      } catch (ResponseStatusException ex) {
        if (ex.getStatusCode().value() == 404) {
          stale.add(item);
          continue;
        }
        throw ex;
      }
      if (!"ACTIVE".equals(sku.skuStatus())) {
        stale.add(item);
        continue;
      }
      CheckoutClients.Listing listing = clients.listing(sku.listingId());
      if (!"APPROVED".equals(listing.listingStatus())) {
        stale.add(item);
        continue;
      }
      CheckoutClients.Product product = null;
      try {
        product = clients.product(listing.productId());
      } catch (ResponseStatusException ex) {
        if (ex.getStatusCode().value() != 404) throw ex;
      }
      UUID flashSaleLineId = item.getFlashSaleLineId();
      boolean flashSaleActive = false;
      Long availableQuantity = null;
      BigDecimal price = sku.price();
      if (flashSaleLineId != null) {
        try {
          CheckoutClients.FlashSaleLine line = clients.flashSaleLine(flashSaleLineId);
          flashSaleActive = "ACTIVE".equals(line.campaignStatus()) && "APPROVED".equals(line.status())
              && sku.id().equals(line.skuId()) && listing.sellerId().equals(line.sellerId());
          availableQuantity = line.allocatedQuantity();
          if (flashSaleActive) price = line.salePrice();
        } catch (ResponseStatusException ex) {
          if (ex.getStatusCode().value() == 404) {
            stale.add(item);
            continue;
          }
          throw ex;
        }
      }
      visible.add(new CartDtos.Item(
        item.getId(),
        sku.id(),
        flashSaleLineId,
        flashSaleActive,
        availableQuantity,
        listing.id(),
        listing.productId(),
        listing.sellerId(),
        product == null ? "Sản phẩm" : product.name(),
        listing.title(),
        sku.sellerSku(),
        price,
        sku.currency(),
        item.getQuantity(),
        sku.warehouseAddressId(),
        item.getCreatedAt(),
        item.getUpdatedAt()
      ));
    }
    if (!stale.isEmpty()) items.deleteAll(stale);
    return summarize(visible);
  }

  private CartDtos.Cart summarize(List<CartDtos.Item> items) {
    if (items.isEmpty()) return emptyCart();
    Set<String> currencies = new TreeSet<>();
    BigDecimal subtotal = BigDecimal.ZERO;
    long totalQuantity = 0;
    for (CartDtos.Item item : items) {
      currencies.add(item.currency());
      subtotal = subtotal.add(item.price().multiply(BigDecimal.valueOf(item.quantity())));
      totalQuantity += item.quantity();
    }
    String currency = currencies.size() == 1 ? currencies.iterator().next() : null;
    return new CartDtos.Cart(items, currency, currency == null ? null : subtotal, items.size(), totalQuantity);
  }

  private CartDtos.Cart emptyCart() {
    return new CartDtos.Cart(List.of(), null, BigDecimal.ZERO, 0, 0);
  }

  private UUID callerId() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (!(auth instanceof JwtAuthenticationToken jwt))
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer authentication is required.");
    try {
      return UUID.fromString(jwt.getToken().getSubject());
    } catch (IllegalArgumentException ex) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid customer subject claim.");
    }
  }
}
