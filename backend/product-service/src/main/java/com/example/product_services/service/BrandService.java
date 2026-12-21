package com.example.product_services.service;

import com.example.product_services.event.outbox.ProductDomainEventOutbox;

import com.example.product_services.config.RedisCacheConfig;
import com.example.product_services.dto.BrandDtos;
import com.example.product_services.entity.BrandEntity;
import com.example.product_services.mapper.BrandMapper;
import com.example.product_services.repository.BrandRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Map;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class BrandService {
  @PersistenceContext private EntityManager entityManager;
  private final BrandRepository repository;
  private final BrandMapper mapper;
  private final SellerOwnershipGuard ownership;
  private final ListingSearchService listingSearch;
  private final ProductDomainEventOutbox eventOutbox;

  public BrandService(BrandRepository repository, BrandMapper mapper, SellerOwnershipGuard ownership,
      ListingSearchService listingSearch, ProductDomainEventOutbox eventOutbox) {
    this.repository = repository;
    this.mapper = mapper;
    this.ownership = ownership;
    this.listingSearch = listingSearch;
    this.eventOutbox = eventOutbox;
  }

  public BrandDtos.Response create(BrandDtos.CreateRequest request) {
    String slug = request.slug().trim();
    if (repository.existsBySlugIgnoreCase(slug))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Brand slug already exists");
    BrandEntity saved = repository.saveAndFlush(mapper.toEntity(request));
    entityManager.refresh(saved);
    eventOutbox.enqueue("brand.created.v1", "BRAND", saved.getId(),
        Map.of("brandId", saved.getId(), "name", saved.getName(), "slug", saved.getSlug()),
        Map.of("type", "ROLE", "role", "ADMIN"));
    return mapper.toResponse(saved);
  }

  @Transactional(readOnly = true)
  public BrandDtos.Response get(UUID id) {
    BrandEntity entity = find(id);
    if (!ownership.isAdministrator() && (!"APPROVED".equals(entity.getApprovalStatus()) || !entity.isActive()))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Brand not found: " + id);
    return mapper.toResponse(entity);
  }

  @Transactional(readOnly = true)
  public Page<BrandDtos.Response> list(Pageable pageable) {
    return (ownership.isAdministrator() ? repository.findAll(pageable)
        : repository.findByApprovalStatusAndActiveTrue("APPROVED", pageable)).map(mapper::toResponse);
  }

  @CacheEvict(cacheNames = RedisCacheConfig.BRAND_BY_ID, key = "#id.toString()")
  public BrandDtos.Response update(UUID id, BrandDtos.UpdateRequest request) {
    BrandEntity entity = find(id);
    String slug = request.slug().trim();
    if (!entity.getSlug().equalsIgnoreCase(slug) && repository.existsBySlugIgnoreCase(slug))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Brand slug already exists");
    mapper.update(entity, request);
    BrandEntity saved = repository.saveAndFlush(entity);
    entityManager.refresh(saved);
    BrandDtos.Response response = mapper.toResponse(saved);
    eventOutbox.enqueue("brand.updated.v1", "BRAND", id,
        Map.of("brandId", id, "name", saved.getName(), "slug", saved.getSlug()),
        Map.of("type", "ROLE", "role", "ADMIN"));
    afterCommit(() -> listingSearch.reindexByBrandId(id));
    return response;
  }

  @CacheEvict(cacheNames = RedisCacheConfig.BRAND_BY_ID, key = "#id.toString()")
  public void delete(UUID id) {
    BrandEntity entity = find(id);
    eventOutbox.enqueue("brand.deleted.v1", "BRAND", id,
        Map.of("brandId", id, "name", entity.getName(), "slug", entity.getSlug()),
        Map.of("type", "ROLE", "role", "ADMIN"));
    repository.delete(entity);
  }

  private void afterCommit(Runnable action) {
    if (!org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
      action.run(); return;
    }
    org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
        new org.springframework.transaction.support.TransactionSynchronization() {
          @Override public void afterCommit() { action.run(); }
        });
  }

  private BrandEntity find(UUID id) {
    return repository.findById(id).orElseThrow(() ->
        new ResponseStatusException(HttpStatus.NOT_FOUND, "Brand not found: " + id));
  }
}
