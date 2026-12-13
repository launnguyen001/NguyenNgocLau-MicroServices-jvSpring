package com.example.product_services.service;

import com.example.product_services.document.SkuSpecificationDocument;
import com.example.product_services.dto.SkuSpecificationDtos;
import com.example.product_services.entity.ProductListingEntity;
import com.example.product_services.entity.SkuEntity;
import com.example.product_services.mapper.SkuSpecificationMapper;
import com.example.product_services.repository.ProductListingRepository;
import com.example.product_services.repository.SkuRepository;
import com.example.product_services.repository.SkuSpecificationRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SkuSpecificationService {

  private final SkuSpecificationRepository specifications;
  private final SkuRepository skus;
  private final SkuSpecificationMapper mapper;
  private final ProductListingRepository listings;
  private final SellerOwnershipGuard sellerOwnershipGuard;
  private final ListingSearchService listingSearch;

  public SkuSpecificationService(
    SkuSpecificationRepository specifications,
    SkuRepository skus,
    SkuSpecificationMapper mapper,
    ProductListingRepository listings,
    SellerOwnershipGuard sellerOwnershipGuard,
    ListingSearchService listingSearch
  ) {
    this.specifications = specifications;
    this.skus = skus;
    this.mapper = mapper;
    this.listings = listings;
    this.sellerOwnershipGuard = sellerOwnershipGuard;
    this.listingSearch = listingSearch;
  }

  public SkuSpecificationDtos.Response create(
    UUID skuId,
    SkuSpecificationDtos.UpsertRequest request
  ) {
    ensureSkuEditable(skuId);
    String id = skuId.toString();
    if (specifications.existsById(id)) {
      throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Specifications already exist for SKU: " + skuId
      );
    }
    Instant now = Instant.now();
    SkuSpecificationDocument document = mapper.toDocument(skuId, request);
    document.setCreatedAt(now);
    document.setUpdatedAt(now);
    SkuSpecificationDocument saved = specifications.save(document);
    listingSearch.index(skus.findById(skuId).orElseThrow().getListingId());
    return mapper.toResponse(saved);
  }

  public SkuSpecificationDtos.Response get(UUID skuId) {
    ensureSkuViewable(skuId);
    return mapper.toResponse(find(skuId));
  }

  public SkuSpecificationDtos.Response update(
    UUID skuId,
    SkuSpecificationDtos.UpsertRequest request
  ) {
    ensureSkuEditable(skuId);
    SkuSpecificationDocument document = find(skuId);
    document.setAttributes(request.attributes());
    if (request.schemaVersion() != null && !request.schemaVersion().isBlank()) {
      document.setSchemaVersion(request.schemaVersion().trim());
    }
    document.setUpdatedAt(Instant.now());
    SkuSpecificationDocument saved = specifications.save(document);
    listingSearch.index(skus.findById(skuId).orElseThrow().getListingId());
    return mapper.toResponse(saved);
  }

  public void delete(UUID skuId) {
    ensureSkuEditable(skuId);
    specifications.delete(find(skuId));
    listingSearch.index(skus.findById(skuId).orElseThrow().getListingId());
  }

  private SkuSpecificationDocument find(UUID skuId) {
    ensureSkuExists(skuId);
    return specifications
      .findById(skuId.toString())
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "SKU specifications not found: " + skuId
        )
      );
  }

  private void ensureSkuEditable(UUID skuId) {
    SkuEntity sku = skus
      .findById(skuId)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "SKU not found: " + skuId
        )
      );
    ProductListingEntity listing = listings
      .findById(sku.getListingId())
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Listing not found: " + sku.getListingId()
        )
      );
    sellerOwnershipGuard.requireActiveMembership(listing.getSellerId());
    if (!sellerOwnershipGuard.isAdministrator() &&
      !"DRAFT".equals(listing.getListingStatus()) &&
      !"REJECTED".equals(listing.getListingStatus())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Specifications can only be changed on draft or rejected listings");
    }
  }

  private void ensureSkuViewable(UUID skuId) {
    SkuEntity sku = skus.findById(skuId)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU not found: " + skuId));
    ProductListingEntity listing = listings.findById(sku.getListingId())
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found: " + sku.getListingId()));
    sellerOwnershipGuard.requireCanViewListing(listing);
    if (!sellerOwnershipGuard.isAdministrator() && !sellerOwnershipGuard.isSeller() &&
      !"ACTIVE".equals(sku.getSkuStatus())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU specifications not found: " + skuId);
    }
  }

  private void ensureSkuExists(UUID skuId) {
    if (!skus.existsById(skuId)) {
      throw new ResponseStatusException(
        HttpStatus.NOT_FOUND,
        "SKU not found: " + skuId
      );
    }
  }
}
