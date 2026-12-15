package com.example.product_services.service;

import com.example.product_services.client.UserServiceClient;
import com.example.product_services.entity.ProductListingEntity;
import com.example.product_services.repository.ProductListingRepository;
import com.example.product_services.repository.ProductRepository;
import com.example.product_services.repository.SkuRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SellerOwnershipGuard {

  private final UserServiceClient userServiceClient;
  private final ProductRepository products;
  private final ProductListingRepository listings;
  private final SkuRepository skus;

  public SellerOwnershipGuard(
    UserServiceClient userServiceClient,
    ProductRepository products,
    ProductListingRepository listings,
    SkuRepository skus
  ) {
    this.userServiceClient = userServiceClient;
    this.products = products;
    this.listings = listings;
    this.skus = skus;
  }

  public void requireActiveMembership(UUID sellerId) {
    requireSellerPermission(sellerId, "listing:manage");
  }

  public void requireSellerPermission(UUID sellerId, String permission) {
    if (isAdministrator()) return;
    Authentication authentication = authentication();
    if (!(authentication instanceof JwtAuthenticationToken jwt)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller access is required");
    }
    UUID userId = currentUserId(jwt);
    boolean hasPermission = userServiceClient.hasSellerPermission(sellerId, userId, permission);
    if (!hasPermission) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN,
        "The seller membership does not grant " + permission + " for this resource");
    }
  }

  public void requireCanManageSku(UUID skuId, String permission) {
    var sku = skus.findById(skuId).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU not found"));
    ProductListingEntity listing = listings.findById(sku.getListingId()).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found"));
    requireSellerPermission(listing.getSellerId(), permission);
  }

  public void requireCanViewListing(ProductListingEntity listing) {
    if (isAdministrator()) return;
    Authentication authentication = authentication();
    if (authentication instanceof JwtAuthenticationToken jwt) {
      UUID userId = currentUserId(jwt);
      if (userServiceClient.hasSellerPermission(listing.getSellerId(), userId, "listing:read")) {
        return;
      }
      // Authenticated but not a member with read access: only public listings are visible.
      if ("APPROVED".equals(listing.getListingStatus()) &&
          products.isPublicProduct(listing.getProductId()) &&
          skus.existsByListingIdAndSkuStatus(listing.getId(), "ACTIVE")) {
        return;
      }
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
    }
    if ("APPROVED".equals(listing.getListingStatus()) &&
        products.isPublicProduct(listing.getProductId()) &&
        skus.existsByListingIdAndSkuStatus(listing.getId(), "ACTIVE")) return;
    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
  }

  public boolean isAdministrator() {
    Authentication authentication = authentication();
    return authentication != null && authentication.getAuthorities().stream()
      .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
  }

  public boolean isInventoryService() {
    Authentication authentication = authentication();
    return authentication != null && authentication.getAuthorities().stream()
      .anyMatch(authority -> "ROLE_ORDER_SERVICE".equals(authority.getAuthority()));
  }

  public boolean isSeller() {
    Authentication authentication = authentication();
    return authentication != null && authentication.getAuthorities().stream()
      .anyMatch(a -> "ROLE_SELLER".equals(a.getAuthority()));
  }

  public List<UUID> activeSellerIds() {
    return activeSellerIdsWithPermission(null);
  }

  public List<UUID> activeSellerIdsWithPermission(String permission) {
    Authentication authentication = authentication();
    if (!(authentication instanceof JwtAuthenticationToken jwt) || !isSeller()) return List.of();
    UUID userId = currentUserId(jwt);
    return sellerIdsFromToken(jwt).stream()
      .filter(id -> userServiceClient.isActiveSellerMember(id, userId))
      .filter(id -> permission == null || userServiceClient.hasSellerPermission(id, userId, permission))
      .toList();
  }

  private Collection<UUID> sellerIdsFromToken(JwtAuthenticationToken jwt) {
    Object claim = jwt.getToken().getClaims().get("seller_ids");
    if (!(claim instanceof Collection<?> values)) return List.of();
    return values.stream().filter(String.class::isInstance).map(String.class::cast)
      .map(value -> {
        try { return UUID.fromString(value); }
        catch (IllegalArgumentException ex) { return null; }
      }).filter(java.util.Objects::nonNull).toList();
  }

  private UUID currentUserId(JwtAuthenticationToken jwt) {
    try { return UUID.fromString(jwt.getToken().getSubject()); }
    catch (IllegalArgumentException ex) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid JWT subject");
    }
  }

  private Authentication authentication() {
    return SecurityContextHolder.getContext().getAuthentication();
  }
}
