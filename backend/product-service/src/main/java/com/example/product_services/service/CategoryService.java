package com.example.product_services.service;

import com.example.product_services.event.outbox.ProductDomainEventOutbox;

import com.example.product_services.config.RedisCacheConfig;
import com.example.product_services.dto.CategoryDtos;
import com.example.product_services.entity.CategoryEntity;
import com.example.product_services.mapper.CategoryMapper;
import com.example.product_services.repository.CategoryRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.LinkedHashMap;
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
public class CategoryService {
  @PersistenceContext private EntityManager entityManager;
  private final CategoryRepository repo;
  private final CategoryMapper mapper;
  private final SellerOwnershipGuard ownership;
  private final ListingSearchService listingSearch;
  private final ProductDomainEventOutbox eventOutbox;

  public CategoryService(CategoryRepository repo, CategoryMapper mapper, SellerOwnershipGuard ownership,
      ListingSearchService listingSearch, ProductDomainEventOutbox eventOutbox) {
    this.repo = repo;
    this.mapper = mapper;
    this.ownership = ownership;
    this.listingSearch = listingSearch;
    this.eventOutbox = eventOutbox;
  }

  public CategoryDtos.Response create(CategoryDtos.CreateRequest request) {
    validateParent(request.parentCategoryId(), null);
    String slug = request.slug().trim();
    if (repo.existsBySlugIgnoreCase(slug))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Category slug already exists");
    CategoryEntity saved = repo.saveAndFlush(mapper.toEntity(request));
    entityManager.refresh(saved);
    Map<String,Object> payload = new LinkedHashMap<>();
    payload.put("categoryId", saved.getId());
    payload.put("name", saved.getName());
    payload.put("slug", saved.getSlug());
    payload.put("parentCategoryId", saved.getParentCategoryId());
    eventOutbox.enqueue("category.created.v1", "CATEGORY", saved.getId(), payload,
        Map.of("type", "ROLE", "role", "ADMIN"));
    return mapper.toResponse(saved);
  }

  @Transactional(readOnly = true)
  public CategoryDtos.Response get(UUID id) {
    CategoryEntity entity = find(id);
    if (!ownership.isAdministrator() && (!"APPROVED".equals(entity.getApprovalStatus()) || !entity.isActive()))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found: " + id);
    return mapper.toResponse(entity);
  }

  @Transactional(readOnly = true)
  public Page<CategoryDtos.Response> list(Pageable pageable) {
    return (ownership.isAdministrator() ? repo.findAll(pageable)
        : repo.findByApprovalStatusAndActiveTrue("APPROVED", pageable)).map(mapper::toResponse);
  }

  @CacheEvict(cacheNames = RedisCacheConfig.CATEGORY_BY_ID, key = "#id.toString()")
  public CategoryDtos.Response update(UUID id, CategoryDtos.UpdateRequest request) {
    CategoryEntity entity = find(id);
    validateParent(request.parentCategoryId(), id);
    String slug = request.slug().trim();
    if (!entity.getSlug().equalsIgnoreCase(slug) && repo.existsBySlugIgnoreCase(slug))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Category slug already exists");
    mapper.update(entity, request);
    CategoryEntity saved = repo.saveAndFlush(entity);
    entityManager.refresh(saved);
    CategoryDtos.Response response = mapper.toResponse(saved);
    Map<String,Object> payload = new LinkedHashMap<>();
    payload.put("categoryId", id);
    payload.put("name", saved.getName());
    payload.put("slug", saved.getSlug());
    payload.put("parentCategoryId", saved.getParentCategoryId());
    eventOutbox.enqueue("category.updated.v1", "CATEGORY", id, payload,
        Map.of("type", "ROLE", "role", "ADMIN"));
    afterCommit(() -> listingSearch.reindexByCategoryId(id));
    return response;
  }

  @CacheEvict(cacheNames = RedisCacheConfig.CATEGORY_BY_ID, key = "#id.toString()")
  public void delete(UUID id) {
    CategoryEntity entity = find(id);
    eventOutbox.enqueue("category.deleted.v1", "CATEGORY", id,
        Map.of("categoryId", id, "name", entity.getName(), "slug", entity.getSlug()),
        Map.of("type", "ROLE", "role", "ADMIN"));
    repo.delete(entity);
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

  private void validateParent(UUID parent, UUID self) {
    if (parent == null) return;
    if (parent.equals(self))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category cannot be its own parent");
    CategoryEntity parentEntity = repo.findById(parent).orElseThrow(() ->
        new ResponseStatusException(HttpStatus.NOT_FOUND, "Parent category not found: " + parent));
    if (!"APPROVED".equals(parentEntity.getApprovalStatus()) || !parentEntity.isActive())
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Parent category must be approved and active");
  }

  private CategoryEntity find(UUID id) {
    return repo.findById(id).orElseThrow(() ->
        new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found: " + id));
  }
}
