package com.example.product_services.service;

import com.example.product_services.client.UserServiceClient;
import java.util.UUID;
import java.util.List;
import java.util.Collection;
import com.example.product_services.repository.ProductRepository;
import com.example.product_services.entity.ProductListingEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SellerOwnershipGuard {

  private final UserServiceClient userServiceClient;
  private final ProductRepository products;

  public SellerOwnershipGuard(
    UserServiceClient userServiceClient,
    ProductRepository products
  ) {
    this.userServiceClient = userServiceClient;
    this.products = products;
  }

  public void requireActiveMembership(UUID sellerId) {
    var authentication = authentication();
    if (isAdministrator()) return;
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
      throw new ResponseStatusException(
        HttpStatus.UNAUTHORIZED,
        "An authenticated seller is required"
      );
    }
    if (!isSeller()) throw new ResponseStatusException(
      HttpStatus.FORBIDDEN,
      "Seller access is required"
    );
    if (!sellerIdsFromToken(jwtAuthentication).contains(sellerId)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller does not own this listing");
    }
    UUID userId = UUID.fromString(jwtAuthentication.getToken().getSubject());
    if (!userServiceClient.hasSellerPermission(sellerId, userId, "listing:manage")) {
      throw new ResponseStatusException(
        HttpStatus.FORBIDDEN,
        "The authenticated seller member does not have listing:manage permission"
      );
    }
  }

  public void requireCanViewListing(ProductListingEntity listing) {
    if (isAdministrator()) return;
    var authentication = authentication();
    if (isSeller() && authentication instanceof JwtAuthenticationToken jwt) {
      if (sellerIdsFromToken(jwt).contains(listing.getSellerId())) {
        UUID userId = UUID.fromString(jwt.getToken().getSubject());
        if (!userServiceClient.hasSellerPermission(listing.getSellerId(), userId, "listing:read"))
          throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
        return;
      }
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
    }
    if (
      "APPROVED".equals(listing.getListingStatus()) &&
      products.isPublicProduct(listing.getProductId())
    ) return;
    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
  }

  public boolean isAdministrator() {
    var authentication = authentication();
    return authentication != null && authentication.getAuthorities().stream()
      .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
  }

  public boolean isSeller() {
    var authentication = authentication();
    return authentication != null && authentication.getAuthorities().stream()
      .anyMatch(authority -> "ROLE_SELLER".equals(authority.getAuthority()));
  }

  public List<UUID> activeSellerIds() {
    var authentication = authentication();
    if (!(authentication instanceof JwtAuthenticationToken jwt) || !isSeller()) return List.of();
    UUID userId = UUID.fromString(jwt.getToken().getSubject());
    return sellerIdsFromToken(jwt).stream()
      .filter(sellerId -> userServiceClient.isActiveSellerMember(sellerId, userId))
      .toList();
  }

  private Collection<UUID> sellerIdsFromToken(JwtAuthenticationToken jwt) {
    Object claim = jwt.getToken().getClaims().get("seller_ids");
    if (!(claim instanceof Collection<?> values)) return List.of();
    return values.stream()
      .filter(String.class::isInstance)
      .map(String.class::cast)
      .map(UUID::fromString)
      .toList();
  }

  private org.springframework.security.core.Authentication authentication() {
    return SecurityContextHolder.getContext().getAuthentication();
  }
}
