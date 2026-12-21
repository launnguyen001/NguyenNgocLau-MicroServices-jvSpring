package com.example.product_services.service;

import com.example.product_services.event.outbox.ProductDomainEventOutbox;

import com.example.product_services.client.UserServiceClient;
import com.example.product_services.client.UserServiceClient.SellerSnapshot;
import com.example.product_services.dto.ProductListingDtos;
import com.example.product_services.entity.ProductEntity;
import com.example.product_services.entity.ProductListingEntity;
import com.example.product_services.mapper.ProductListingMapper;
import com.example.product_services.repository.ProductListingRepository;
import com.example.product_services.repository.ProductRepository;
import java.util.UUID;
import java.util.Map;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ProductListingService {

  private final ProductListingRepository listings;
  private final ProductRepository products;
  private final ProductListingMapper mapper;
  private final UserServiceClient userServiceClient;
  private final SellerOwnershipGuard sellerOwnershipGuard;
  private final ListingSearchService listingSearch;
  private final ProductDomainEventOutbox eventOutbox;

  public ProductListingService(
    ProductListingRepository listings,
    ProductRepository products,
    ProductListingMapper mapper,
    UserServiceClient userServiceClient,
    SellerOwnershipGuard sellerOwnershipGuard,
    ListingSearchService listingSearch,
    ProductDomainEventOutbox eventOutbox
  ) {
    this.listings = listings;
    this.products = products;
    this.mapper = mapper;
    this.userServiceClient = userServiceClient;
    this.sellerOwnershipGuard = sellerOwnershipGuard;
    this.listingSearch = listingSearch;
    this.eventOutbox = eventOutbox;
  }

  public ProductListingDtos.Response create(ProductListingDtos.CreateRequest request) {
    ProductEntity product = products.findById(request.productId()).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found: " + request.productId())
    );
    if (!products.isPublicProduct(product.getId())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Only approved and active products can be listed by sellers");
    }

    SellerSnapshot seller = userServiceClient.getSeller(request.sellerId());
    if (!"ACTIVE".equals(seller.accountStatus()) || !"VERIFIED".equals(seller.verificationStatus())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller must be ACTIVE and VERIFIED before creating a listing");
    }
    sellerOwnershipGuard.requireActiveMembership(request.sellerId());

    if (listings.existsByProductIdAndSellerId(request.productId(), request.sellerId())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Seller already has a listing for this product");
    }

    ProductListingEntity entity = mapper.toEntity(request);
    entity.setSellerDisplayName(seller.displayName());
    entity.setSellerSlug(seller.slug());
    ProductListingEntity saved = listings.saveAndFlush(entity);
    ProductListingDtos.Response response = mapper.toResponse(saved);
    afterCommit(() -> listingSearch.index(saved.getId()));
    return response;
  }

  @Transactional(readOnly = true)
  public ProductListingDtos.Response get(UUID id) {
    ProductListingEntity listing = find(id);
    sellerOwnershipGuard.requireCanViewListing(listing);
    return mapper.toResponse(listing);
  }

  @Transactional(readOnly = true)
  public Page<ProductListingDtos.Response> list(Pageable pageable) {
    Page<ProductListingEntity> result;
    if (sellerOwnershipGuard.isAdministrator()) {
      result = listings.findAll(pageable);
    } else if (sellerOwnershipGuard.isSeller()) {
      var sellerIds = sellerOwnershipGuard.activeSellerIds();
      result = sellerIds.isEmpty()
        ? Page.empty(pageable)
        : listings.findBySellerIdIn(sellerIds, pageable);
    } else {
      result = listings.findPublicListings(pageable);
    }
    return result.map(mapper::toResponse);
  }

  @Transactional(readOnly = true)
  public Page<ProductListingDtos.Response> listMine(Pageable pageable) {
    if (sellerOwnershipGuard.isAdministrator()) return listings.findAll(pageable).map(mapper::toResponse);
    if (!sellerOwnershipGuard.isSeller()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller access is required");
    var sellerIds = sellerOwnershipGuard.activeSellerIds();
    return sellerIds.isEmpty()
      ? Page.empty(pageable)
      : listings.findBySellerIdIn(sellerIds, pageable).map(mapper::toResponse);
  }

  public ProductListingDtos.Response update(UUID id, ProductListingDtos.UpdateRequest request) {
    ProductListingEntity entity = find(id);
    sellerOwnershipGuard.requireActiveMembership(entity.getSellerId());
    if (!sellerOwnershipGuard.isAdministrator() && "APPROVED".equals(entity.getListingStatus())) {
      throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Approved listings cannot be edited"
      );
    }
    mapper.update(entity, request);
    ProductListingEntity saved = listings.saveAndFlush(entity);
    ProductListingDtos.Response response = mapper.toResponse(saved);
    afterCommit(() -> listingSearch.index(id));
    return response;
  }

  public ProductListingDtos.Response updateStatus(
    UUID id,
    ProductListingDtos.StatusRequest request
  ) {
    ProductListingEntity listing = find(id);
    String status = request.listingStatus();
    String current = listing.getListingStatus();
    if (sellerOwnershipGuard.isAdministrator()) {
      boolean validTransition = switch (status) {
        case "APPROVED" -> "PENDING_REVIEW".equals(current) || "REJECTED".equals(current) || "PAUSED".equals(current) || "SUSPENDED".equals(current);
        case "REJECTED" -> "PENDING_REVIEW".equals(current) || "REJECTED".equals(current) || "SUSPENDED".equals(current);
        case "PAUSED" -> "APPROVED".equals(current);
        case "SUSPENDED" -> "APPROVED".equals(current);
        case "ARCHIVED" -> "APPROVED".equals(current) || "PAUSED".equals(current);
        case "PENDING_REVIEW" -> "DRAFT".equals(current) || "REJECTED".equals(current);
        default -> false;
      };
      if (!validTransition) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Invalid listing transition: " + current + " -> " + status);
      }
      listing.setListingStatus(status);
      listing.setRejectionReason(("REJECTED".equals(status) || "SUSPENDED".equals(status)) ? request.rejectionReason() : null);
      if ("PENDING_REVIEW".equals(status)) {
        listing.setSubmittedAt(Instant.now());
        listing.setReviewedAt(null);
        listing.setReviewedByUserId(null);
      } else if ("APPROVED".equals(status) || "REJECTED".equals(status) || "SUSPENDED".equals(status)) {
        if (("REJECTED".equals(status) || "SUSPENDED".equals(status)) &&
            (request.rejectionReason() == null || request.rejectionReason().isBlank())) {
          throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reason is required for rejection or suspension");
        }
        listing.setReviewedAt(Instant.now());
        listing.setReviewedByUserId(currentUserId());
      }
    } else {
      sellerOwnershipGuard.requireActiveMembership(listing.getSellerId());
      boolean validSellerTransition = switch (status) {
        case "PENDING_REVIEW" -> "DRAFT".equals(current) || "REJECTED".equals(current) || "SUSPENDED".equals(current);
        case "PAUSED" -> "APPROVED".equals(current);
        case "APPROVED" -> "PAUSED".equals(current);
        case "ARCHIVED" -> "APPROVED".equals(current) || "PAUSED".equals(current);
        default -> false;
      };
      if (!validSellerTransition) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Invalid seller listing transition: " + current + " -> " + status);
      }
      listing.setListingStatus(status);
      if ("PENDING_REVIEW".equals(status)) {
        listing.setSubmittedAt(Instant.now());
        listing.setRejectionReason(null);
      }
    }
    ProductListingEntity saved = listings.saveAndFlush(listing);
    ProductListingDtos.Response response = mapper.toResponse(saved);
    if ("PENDING_REVIEW".equals(status) && !sellerOwnershipGuard.isAdministrator()) {
      eventOutbox.enqueue("listing.submitted.v1", "LISTING", saved.getId(),
        Map.of("listingId", saved.getId(), "productId", saved.getProductId(),
          "sellerId", saved.getSellerId(), "title", saved.getTitle() == null ? "" : saved.getTitle()),
        Map.of("type", "ROLE", "role", "ADMIN"));
    } else if (sellerOwnershipGuard.isAdministrator() &&
        java.util.Set.of("APPROVED", "REJECTED", "PAUSED", "SUSPENDED", "ARCHIVED").contains(status)) {
      String eventType = "listing." + status.toLowerCase(java.util.Locale.ROOT) + ".v1";
      eventOutbox.enqueue(eventType, "LISTING", saved.getId(),
        Map.of("listingId", saved.getId(), "productId", saved.getProductId(),
          "sellerId", saved.getSellerId(), "status", status,
          "reason", ("REJECTED".equals(status) || "SUSPENDED".equals(status)) && request.rejectionReason() != null
            ? request.rejectionReason().trim() : ""),
        Map.of("type", "SELLER_MEMBERS", "sellerId", saved.getSellerId()));
    } else if (!sellerOwnershipGuard.isAdministrator() &&
        java.util.Set.of("APPROVED", "PAUSED", "ARCHIVED").contains(status)) {
      eventOutbox.enqueue("listing." + status.toLowerCase(java.util.Locale.ROOT) + ".v1",
        "LISTING", saved.getId(),
        Map.of("listingId", saved.getId(), "productId", saved.getProductId(),
          "sellerId", saved.getSellerId(), "status", status),
        Map.of("type", "SELLER_MEMBERS", "sellerId", saved.getSellerId()));
    }
    afterCommit(() -> listingSearch.index(id));
    return response;
  }

  public void delete(UUID id) {
    ProductListingEntity entity = find(id);
    sellerOwnershipGuard.requireActiveMembership(entity.getSellerId());
    if (!sellerOwnershipGuard.isAdministrator() && "APPROVED".equals(entity.getListingStatus())) {
      throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Approved listings cannot be deleted"
      );
    }
    eventOutbox.enqueue("listing.deleted.v1", "LISTING", id,
      Map.of("listingId", id, "productId", entity.getProductId(),
        "sellerId", entity.getSellerId(), "title", entity.getTitle() == null ? "" : entity.getTitle()),
      Map.of("type", "SELLER_MEMBERS", "sellerId", entity.getSellerId()));
    listings.delete(entity);
    afterCommit(() -> listingSearch.delete(id));
  }

  private void afterCommit(Runnable action) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      action.run();
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
      @Override public void afterCommit() { action.run(); }
    });
  }

  private ProductListingEntity find(UUID id) {
    return listings.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found: " + id));
  }

  private UUID currentUserId() {
    var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken jwt) {
      return UUID.fromString(jwt.getToken().getSubject());
    }
    return null;
  }
}
