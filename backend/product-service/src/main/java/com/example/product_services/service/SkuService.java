package com.example.product_services.service;

import com.example.product_services.client.UserServiceClient;
import com.example.product_services.dto.SkuDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.SkuMapper;
import com.example.product_services.repository.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class SkuService {

  private final SkuRepository skus;
  private final ProductListingRepository listings;
  private final SkuMapper mapper;
  private final SellerOwnershipGuard sellerOwnershipGuard;
  private final UserServiceClient userServiceClient;
  private final ListingSearchService listingSearch;

  public SkuService(
    SkuRepository s,
    ProductListingRepository l,
    SkuMapper m,
    SellerOwnershipGuard guard,
    UserServiceClient userServiceClient,
    ListingSearchService listingSearch
  ) {
    skus = s;
    listings = l;
    mapper = m;
    sellerOwnershipGuard = guard;
    this.userServiceClient = userServiceClient;
    this.listingSearch = listingSearch;
  }

  public SkuDtos.Response create(SkuDtos.CreateRequest r) {
    ProductListingEntity listing = ensureEditable(r.listingId());
    if (
      skus.existsByListingIdAndSellerSku(r.listingId(), r.sellerSku().trim())
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Seller SKU already exists in this listing"
    );
    if (r.warehouseAddressId() != null) {
      requireWarehouse(listing.getSellerId(), r.warehouseAddressId());
    }
    SkuEntity saved = skus.save(mapper.toEntity(r));
    afterCommit(() -> listingSearch.index(listing.getId()));
    return mapper.toResponse(saved);
  }

  @Transactional(readOnly = true)
  public SkuDtos.Response get(UUID id) {
    SkuEntity sku = find(id);
    sellerOwnershipGuard.requireCanViewListing(ensureExists(sku.getListingId()));
    if (!sellerOwnershipGuard.isAdministrator() && !sellerOwnershipGuard.isSeller() && !"ACTIVE".equals(sku.getSkuStatus())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU not found: " + id);
    }
    return mapper.toResponse(sku);
  }

  @Transactional(readOnly = true)
  public List<SkuDtos.Response> list(UUID listingId) {
    sellerOwnershipGuard.requireCanViewListing(ensureExists(listingId));
    List<SkuEntity> visible = sellerOwnershipGuard.isAdministrator() || sellerOwnershipGuard.isSeller()
      ? skus.findByListingId(listingId)
      : skus.findByListingIdAndSkuStatus(listingId, "ACTIVE");
    return visible
      .stream()
      .map(mapper::toResponse)
      .toList();
  }

  public SkuDtos.Response update(UUID id, SkuDtos.UpdateRequest r) {
    SkuEntity e = find(id);
    ensureEditable(e.getListingId());
    String sku = r.sellerSku().trim();
    if (
      !e.getSellerSku().equals(sku) &&
      skus.existsByListingIdAndSellerSku(e.getListingId(), sku)
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Seller SKU already exists in this listing"
    );
    mapper.update(e, r);
    SkuEntity saved = skus.save(e);
    afterCommit(() -> listingSearch.index(e.getListingId()));
    return mapper.toResponse(saved);
  }

  /**
   * Warehouse can be corrected without reopening an approved SKU/listing.
   * The seller still has to be an active member of the owning listing.
   */
  public SkuDtos.Response assignWarehouse(UUID id, UUID warehouseAddressId) {
    SkuEntity e = find(id);
    ProductListingEntity listing = ensureExists(e.getListingId());
    sellerOwnershipGuard.requireActiveMembership(listing.getSellerId());
    requireWarehouse(listing.getSellerId(), warehouseAddressId);
    e.setWarehouseAddressId(warehouseAddressId);
    return mapper.toResponse(skus.save(e));
  }

  public void delete(UUID id) {
    SkuEntity e = find(id);
    ensureEditable(e.getListingId());
    skus.delete(e);
    afterCommit(() -> listingSearch.index(e.getListingId()));
  }

  private void afterCommit(Runnable action) {
    if (!org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
      action.run();
      return;
    }
    org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
      new org.springframework.transaction.support.TransactionSynchronization() {
        @Override public void afterCommit() { action.run(); }
      });
  }

  private ProductListingEntity ensureEditable(UUID id) {
    ProductListingEntity l = ensureExists(id);
    sellerOwnershipGuard.requireActiveMembership(l.getSellerId());
    if (!sellerOwnershipGuard.isAdministrator() && (
      !"DRAFT".equals(l.getListingStatus()) &&
      !"REJECTED".equals(l.getListingStatus())
    )) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "SKUs can only be changed on draft or rejected listings"
    );
    return l;
  }

  private void requireWarehouse(UUID sellerId, UUID warehouseAddressId) {
    var address = userServiceClient.getSellerAddress(sellerId, warehouseAddressId);
    if (address == null || (!"WAREHOUSE".equals(address.addressType()) && !"BUSINESS".equals(address.addressType()))) {
      throw new ResponseStatusException(
        HttpStatus.BAD_REQUEST,
        "SKU warehouse must be a WAREHOUSE or BUSINESS address of the seller."
      );
    }
    if (!sellerId.equals(address.sellerId())) {
      throw new ResponseStatusException(
        HttpStatus.BAD_REQUEST,
        "SKU warehouse does not belong to the listing seller."
      );
    }
  }

  private ProductListingEntity ensureExists(UUID id) {
    return listings
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Listing not found: " + id
        )
      );
  }

  private SkuEntity find(UUID id) {
    return skus
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "SKU not found: " + id
        )
      );
  }
}
