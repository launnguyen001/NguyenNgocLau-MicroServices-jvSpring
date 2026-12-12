package com.example.product_services.service;

import com.example.product_services.config.RedisCacheConfig;
import com.example.product_services.dto.ProductDtos;
import com.example.product_services.entity.ProductEntity;
import com.example.product_services.mapper.ProductMapper;
import com.example.product_services.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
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

  public ProductService(
    ProductRepository p,
    BrandRepository b,
    CategoryRepository c,
    ProductMapper m,
    ProductSearchService s
  ) {
    products = p;
    brands = b;
    categories = c;
    mapper = m;
    search = s;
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
    afterCommit(() -> search.index(response));
    return response;
  }

  @Transactional(readOnly = true)
  @Cacheable(
    cacheNames = RedisCacheConfig.PRODUCT_BY_ID,
    key = "#id.toString()"
  )
  public ProductDtos.Response get(UUID id) {
    return mapper.toResponse(find(id));
  }

  @Transactional(readOnly = true)
  public Page<ProductDtos.Response> list(Pageable p) {
    return products.findAll(p).map(mapper::toResponse);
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

  @CachePut(cacheNames = RedisCacheConfig.PRODUCT_BY_ID, key = "#id.toString()")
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
    afterCommit(() -> search.index(response));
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
    if (!brands.existsById(brandId)) throw new ResponseStatusException(
      HttpStatus.NOT_FOUND,
      "Brand not found: " + brandId
    );
    if (!categories.existsById(categoryId)) throw new ResponseStatusException(
      HttpStatus.NOT_FOUND,
      "Category not found: " + categoryId
    );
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
}
