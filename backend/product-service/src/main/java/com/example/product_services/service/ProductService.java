package com.example.product_services.service;

import com.example.product_services.event.outbox.ProductDomainEventOutbox;

import com.example.product_services.config.RedisCacheConfig;
import com.example.product_services.dto.ProductDtos;
import com.example.product_services.entity.ProductEntity;
import com.example.product_services.entity.BrandEntity;
import com.example.product_services.entity.CategoryEntity;
import com.example.product_services.mapper.ProductMapper;
import com.example.product_services.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.UUID;
import java.util.Map;
import java.time.Instant;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ProductService {

  @PersistenceContext
  private EntityManager entityManager;

  private final ProductRepository products;
  private final BrandRepository brands;
  private final CategoryRepository categories;
  private final ProductMapper mapper;
  private final ProductSearchService search;
  private final ListingSearchService listingSearch;
  private final SellerOwnershipGuard sellerOwnershipGuard;
  private final ProductDomainEventOutbox eventOutbox;

  public ProductService(
    ProductRepository p,
    BrandRepository b,
    CategoryRepository c,
    ProductMapper m,
    ProductSearchService s,
    ListingSearchService listingSearch,
    SellerOwnershipGuard ownershipGuard,
    ProductDomainEventOutbox eventOutbox
  ) {
    products = p;
    brands = b;
    categories = c;
    mapper = m;
    search = s;
    this.listingSearch = listingSearch;
    sellerOwnershipGuard = ownershipGuard;
    this.eventOutbox = eventOutbox;
  }

  public ProductDtos.Response create(ProductDtos.CreateRequest r) {
    validateReferences(r.brandId(), r.categoryId());
    if (
      products.existsBySlugIgnoreCase(r.slug().trim())
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Product slug already exists"
    );
    ProductEntity saved = products.saveAndFlush(mapper.toEntity(r));
    entityManager.refresh(saved);
    ProductDtos.Response response = mapper.toResponse(saved);
    afterCommit(() -> { search.index(response); listingSearch.reindexByProductId(response.id()); });
    return response;
  }

  public ProductDtos.Response submit(ProductDtos.SubmissionRequest request) {
    if (!sellerOwnershipGuard.isSeller() || sellerOwnershipGuard.isAdministrator()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller access is required");
    }
    sellerOwnershipGuard.requireSellerPermission(request.sellerId(), "product:submit");
    validateReferences(request.brandId(), request.categoryId());
    if (products.existsBySlugIgnoreCase(request.slug().trim())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Product slug already exists");
    }
    var createRequest = new ProductDtos.CreateRequest(
      request.brandId(), request.categoryId(), request.name(), request.slug(), request.description()
    );
    ProductEntity entity = mapper.toEntity(createRequest);
    entity.setSubmittedBySellerId(request.sellerId());
    entity.setApprovalStatus("PENDING_REVIEW");
    entity.setSubmittedAt(Instant.now());
    ProductEntity saved = products.saveAndFlush(entity);
    entityManager.refresh(saved);
    ProductDtos.Response response = mapper.toResponse(saved);
    eventOutbox.enqueue("product.submitted.v1", "PRODUCT", saved.getId(),
      Map.of("productId", saved.getId(), "name", saved.getName(), "slug", saved.getSlug(),
        "sellerId", request.sellerId()),
      Map.of("type", "ROLE", "role", "ADMIN"));
    afterCommit(() -> { search.index(response); listingSearch.reindexByProductId(response.id()); });
    return response;
  }

  public ProductDtos.Response updateSubmission(UUID id, ProductDtos.SubmissionRequest request) {
    if (!sellerOwnershipGuard.isSeller() || sellerOwnershipGuard.isAdministrator()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller access is required");
    }
    ProductEntity product = find(id);
    if (product.getSubmittedBySellerId() == null ||
        !product.getSubmittedBySellerId().equals(request.sellerId())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product submission not found");
    }
    sellerOwnershipGuard.requireSellerPermission(request.sellerId(), "product:submit");
    if (!("REJECTED".equals(product.getApprovalStatus()) || "SUSPENDED".equals(product.getApprovalStatus()))) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Only rejected or suspended submissions can be edited and resubmitted");
    }
    validateReferences(request.brandId(), request.categoryId());
    String slug = request.slug().trim();
    if (!product.getSlug().equalsIgnoreCase(slug) && products.existsBySlugIgnoreCaseAndIdNot(slug, id)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Product slug already exists");
    }
    product.setBrandId(request.brandId());
    product.setCategoryId(request.categoryId());
    product.setName(request.name().trim());
    product.setSlug(slug);
    product.setDescription(request.description());
    product.setApprovalStatus("PENDING_REVIEW");
    product.setSubmittedAt(Instant.now());
    product.setReviewedAt(null);
    product.setReviewedByUserId(null);
    product.setRejectionReason(null);
    ProductEntity saved = products.saveAndFlush(product);
    entityManager.refresh(saved);
    ProductDtos.Response response = mapper.toResponse(saved);
    eventOutbox.enqueue("product.submitted.v1", "PRODUCT", saved.getId(),
      Map.of("productId", saved.getId(), "name", saved.getName(), "slug", saved.getSlug(),
        "sellerId", request.sellerId(), "resubmitted", true),
      Map.of("type", "ROLE", "role", "ADMIN"));
    afterCommit(() -> { search.index(response); listingSearch.reindexByProductId(id); });
    return response;
  }

  @Transactional(readOnly = true)
  public Page<ProductDtos.Response> mySubmissions(Pageable pageable) {
    if (!sellerOwnershipGuard.isSeller() || sellerOwnershipGuard.isAdministrator()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller access is required");
    }
    var sellerIds = sellerOwnershipGuard.activeSellerIdsWithPermission("product:submit");
    return sellerIds.isEmpty()
      ? Page.empty(pageable)
      : products.findBySubmittedBySellerIdIn(sellerIds, pageable).map(mapper::toResponse);
  }

  @Transactional(readOnly = true)
  public ProductDtos.Response get(UUID id) {
    if (isAdministrator()) return mapper.toResponse(find(id));
    if (!products.isPublicProduct(id)) throw new ResponseStatusException(
      HttpStatus.NOT_FOUND,
      "Product not found: " + id
    );
    return mapper.toResponse(find(id));
  }

  @Transactional(readOnly = true)
  public Page<ProductDtos.Response> list(Pageable p) {
    Page<ProductEntity> page = isAdministrator()
      ? products.findAll(p)
      : products.findPublicProducts(p);
    return page.map(mapper::toResponse);
  }

  @EventListener(ApplicationReadyEvent.class)
  @Transactional(readOnly = true)
  public void seedSearchIndex() {
    search.reconcile(products.findAll().stream().map(mapper::toResponse).toList());
  }

  @Scheduled(fixedDelayString = "${opensearch.product-reconcile-delay-ms:60000}")
  @Transactional(readOnly = true)
  public void reconcileProductSearchIndex() {
    search.reconcile(products.findAll().stream().map(mapper::toResponse).toList());
  }

  @CacheEvict(cacheNames = RedisCacheConfig.PRODUCT_BY_ID, key = "#id.toString()")
  public ProductDtos.Response update(UUID id, ProductDtos.UpdateRequest r) {
    ProductEntity e = find(id);
    validateReferences(r.brandId(), r.categoryId());
    String slug = r.slug().trim();
    if (
      !e.getSlug().equalsIgnoreCase(slug) &&
      products.existsBySlugIgnoreCase(slug)
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Product slug already exists"
    );
    mapper.update(e, r);
    ProductEntity saved = products.saveAndFlush(e);
    entityManager.refresh(saved);
    ProductDtos.Response response = mapper.toResponse(saved);
    afterCommit(() -> { search.index(response); listingSearch.reindexByProductId(response.id()); });
    return response;
  }

  @CacheEvict(cacheNames = RedisCacheConfig.PRODUCT_BY_ID, key = "#id.toString()")
  public ProductDtos.Response updateApproval(
    UUID id,
    ProductDtos.ApprovalRequest request
  ) {
    ProductEntity product = find(id);
    String current = product.getApprovalStatus();
    String status = request.approvalStatus();
    if (!("APPROVED".equals(status) || "REJECTED".equals(status) || "SUSPENDED".equals(status))) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Admin moderation status must be APPROVED, REJECTED, or SUSPENDED");
    }
    boolean validTransition = switch (status) {
      case "APPROVED", "REJECTED" -> "PENDING_REVIEW".equals(current) || "REJECTED".equals(current) || "SUSPENDED".equals(current);
      case "SUSPENDED" -> "APPROVED".equals(current);
      default -> false;
    };
    if (!validTransition) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid product moderation transition: " + current + " -> " + status);
    }
    if (("REJECTED".equals(status) || "SUSPENDED".equals(status)) &&
        (request.rejectionReason() == null || request.rejectionReason().isBlank())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reason is required for rejected or suspended products");
    }
    product.setApprovalStatus(status);
    product.setRejectionReason(("REJECTED".equals(status) || "SUSPENDED".equals(status)) ? request.rejectionReason().trim() : null);
    product.setReviewedAt(Instant.now());
    product.setReviewedByUserId(currentUserId());
    ProductEntity saved = products.saveAndFlush(product);
    entityManager.refresh(saved);
    ProductDtos.Response response = mapper.toResponse(saved);
    if (saved.getSubmittedBySellerId() != null) {
      eventOutbox.enqueue("product." + status.toLowerCase(java.util.Locale.ROOT) + ".v1",
        "PRODUCT", saved.getId(),
        Map.of("productId", saved.getId(), "name", saved.getName(), "status", status,
          "sellerId", saved.getSubmittedBySellerId(),
          "reason", ("REJECTED".equals(status) || "SUSPENDED".equals(status)) ? request.rejectionReason().trim() : ""),
        Map.of("type", "SELLER_MEMBERS", "sellerId", saved.getSubmittedBySellerId()));
    }
    afterCommit(() -> { search.index(response); listingSearch.reindexByProductId(response.id()); });
    return response;
  }

  @CacheEvict(cacheNames = RedisCacheConfig.PRODUCT_BY_ID, key = "#id.toString()")
  public ProductDtos.Response updateActive(UUID id, boolean active) {
    ProductEntity product = find(id);
    product.setActive(active);
    ProductEntity saved = products.saveAndFlush(product);
    entityManager.refresh(saved);
    ProductDtos.Response response = mapper.toResponse(saved);
    afterCommit(() -> { search.index(response); listingSearch.reindexByProductId(response.id()); });
    return response;
  }

  @CacheEvict(
    cacheNames = RedisCacheConfig.PRODUCT_BY_ID,
    key = "#id.toString()"
  )
  public void delete(UUID id) {
    products.delete(find(id));
    afterCommit(() -> search.delete(id));
  }

  private void afterCommit(Runnable action) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      action.run();
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
      @Override
      public void afterCommit() {
        action.run();
      }
    });
  }

  private void validateReferences(UUID brandId, UUID categoryId) {
    BrandEntity brand = brands.findById(brandId).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Brand not found: " + brandId));
    CategoryEntity category = categories.findById(categoryId).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found: " + categoryId));
    if (!"APPROVED".equals(brand.getApprovalStatus()) || !brand.isActive()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Brand must be approved and active");
    }
    if (!"APPROVED".equals(category.getApprovalStatus()) || !category.isActive()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Category must be approved and active");
    }
  }

  private ProductEntity find(UUID id) {
    return products
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Product not found: " + id
        )
      );
  }

  private boolean isAdministrator() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication != null && authentication.getAuthorities().stream()
      .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
  }

  private UUID currentUserId() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof JwtAuthenticationToken jwt) {
      return UUID.fromString(jwt.getToken().getSubject());
    }
    return null;
  }
}
