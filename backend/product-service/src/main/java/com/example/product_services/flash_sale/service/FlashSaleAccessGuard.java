package com.example.product_services.flash_sale.service;

import com.example.product_services.entity.ProductListingEntity;
import com.example.product_services.entity.SkuEntity;
import com.example.product_services.repository.ProductListingRepository;
import com.example.product_services.repository.SkuRepository;
import com.example.product_services.service.SellerOwnershipGuard;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Flash Sale authorization built on the existing seller ownership / JWT authority model. */
@Component
public class FlashSaleAccessGuard {

  private final SellerOwnershipGuard ownership;
  private final SkuRepository skus;
  private final ProductListingRepository listings;

  public FlashSaleAccessGuard(
    SellerOwnershipGuard ownership,
    SkuRepository skus,
    ProductListingRepository listings
  ) {
    this.ownership = ownership;
    this.skus = skus;
    this.listings = listings;
  }

  public void requireAdmin() {
    if (!ownership.isAdministrator()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "ROLE_ADMIN is required");
    }
  }

  /** Admin HTTP callers, order-service callers, and trusted internal scheduler (no auth context). */
  public void requireAdminOrSystem() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || !auth.isAuthenticated() ||
        "anonymousUser".equals(auth.getPrincipal())) {
      return;
    }
    if (ownership.isAdministrator() || ownership.isInventoryService()) return;
    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "ROLE_ADMIN is required");
  }

  public void requireSellerOwnership(UUID sellerId) {
    ownership.requireSellerPermission(sellerId, "listing:manage");
  }

  public UUID requireSellerId(UUID skuId) {
    SkuEntity sku = skus.findById(skuId).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU not found"));
    ProductListingEntity listing = listings.findById(sku.getListingId()).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found"));
    ownership.requireSellerPermission(listing.getSellerId(), "listing:manage");
    return listing.getSellerId();
  }
}
