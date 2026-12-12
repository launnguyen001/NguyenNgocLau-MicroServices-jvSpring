package com.example.product_services.service;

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

  public SkuService(
    SkuRepository s,
    ProductListingRepository l,
    SkuMapper m,
    SellerOwnershipGuard guard
  ) {
    skus = s;
    listings = l;
    mapper = m;
    sellerOwnershipGuard = guard;
  }

  public SkuDtos.Response create(SkuDtos.CreateRequest r) {
    ensureEditable(r.listingId());
    if (
      skus.existsByListingIdAndSellerSku(r.listingId(), r.sellerSku().trim())
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Seller SKU already exists in this listing"
    );
    return mapper.toResponse(skus.save(mapper.toEntity(r)));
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
    return mapper.toResponse(skus.save(e));
  }

  public void delete(UUID id) {
    SkuEntity e = find(id);
    ensureEditable(e.getListingId());
    skus.delete(e);
  }

  private void ensureEditable(UUID id) {
    ProductListingEntity l = ensureExists(id);
    sellerOwnershipGuard.requireActiveMembership(l.getSellerId());
    if (!sellerOwnershipGuard.isAdministrator() && (
      !"DRAFT".equals(l.getListingStatus()) &&
      !"REJECTED".equals(l.getListingStatus())
    )) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "SKUs can only be changed on draft or rejected listings"
    );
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
