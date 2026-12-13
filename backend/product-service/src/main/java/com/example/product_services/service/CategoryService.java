package com.example.product_services.service;

import com.example.product_services.config.RedisCacheConfig;
import com.example.product_services.dto.CategoryDtos;
import com.example.product_services.entity.CategoryEntity;
import com.example.product_services.mapper.CategoryMapper;
import com.example.product_services.repository.CategoryRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CategoryService {

  @PersistenceContext
  private EntityManager entityManager;

  private final CategoryRepository repo;
  private final CategoryMapper mapper;
  private final SellerOwnershipGuard ownership;
  private final ListingSearchService listingSearch;

  public CategoryService(CategoryRepository repo, CategoryMapper mapper, SellerOwnershipGuard ownership, ListingSearchService listingSearch) {
    this.repo = repo;
    this.mapper = mapper;
    this.ownership = ownership;
    this.listingSearch = listingSearch;
  }

  public CategoryDtos.Response create(CategoryDtos.CreateRequest r) {
    validateParent(r.parentCategoryId(), null);
    if (
      repo.existsBySlugIgnoreCase(r.slug().trim())
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Category slug already exists"
    );
    CategoryEntity saved = repo.saveAndFlush(mapper.toEntity(r));
    entityManager.refresh(saved);
    return mapper.toResponse(saved);
  }

  @Transactional(readOnly = true)
  public CategoryDtos.Response get(UUID id) {
    CategoryEntity entity = find(id);
    if (!ownership.isAdministrator() && (!"APPROVED".equals(entity.getApprovalStatus()) || !entity.isActive())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found: " + id);
    }
    return mapper.toResponse(entity);
  }

  @Transactional(readOnly = true)
  public Page<CategoryDtos.Response> list(Pageable p) {
    return (ownership.isAdministrator() ? repo.findAll(p) : repo.findByApprovalStatusAndActiveTrue("APPROVED", p)).map(mapper::toResponse);
  }

  @CacheEvict(cacheNames = RedisCacheConfig.CATEGORY_BY_ID, key = "#id.toString()")
  public CategoryDtos.Response update(UUID id, CategoryDtos.UpdateRequest r) {
    CategoryEntity e = find(id);
    validateParent(r.parentCategoryId(), id);
    String slug = r.slug().trim();
    if (
      !e.getSlug().equalsIgnoreCase(slug) && repo.existsBySlugIgnoreCase(slug)
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Category slug already exists"
    );
    mapper.update(e, r);
    CategoryEntity saved = repo.saveAndFlush(e);
    entityManager.refresh(saved);
    CategoryDtos.Response response = mapper.toResponse(saved);
    afterCommit(() -> listingSearch.reindexByCategoryId(id));
    return response;
  }

  @CacheEvict(
    cacheNames = RedisCacheConfig.CATEGORY_BY_ID,
    key = "#id.toString()"
  )
  public void delete(UUID id) {
    repo.delete(find(id));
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

  private void validateParent(UUID parent, UUID self) {
    if (parent == null) return;
    if (parent.equals(self)) throw new ResponseStatusException(
      HttpStatus.BAD_REQUEST,
      "Category cannot be its own parent"
    );
    CategoryEntity parentEntity = repo.findById(parent).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Parent category not found: " + parent));
    if (!"APPROVED".equals(parentEntity.getApprovalStatus()) || !parentEntity.isActive()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Parent category must be approved and active");
    }
  }

  private CategoryEntity find(UUID id) {
    return repo
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Category not found: " + id
        )
      );
  }
}
