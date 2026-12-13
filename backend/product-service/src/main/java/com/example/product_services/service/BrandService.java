package com.example.product_services.service;

import com.example.product_services.config.RedisCacheConfig;
import com.example.product_services.dto.BrandDtos;
import com.example.product_services.entity.BrandEntity;
import com.example.product_services.mapper.BrandMapper;
import com.example.product_services.repository.BrandRepository;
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
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class BrandService {

  @PersistenceContext
  private EntityManager entityManager;

  private final BrandRepository repository;
  private final BrandMapper mapper;

  public BrandService(BrandRepository repository, BrandMapper mapper) {
    this.repository = repository;
    this.mapper = mapper;
  }

  public BrandDtos.Response create(BrandDtos.CreateRequest request) {
    String slug = request.slug().trim();
    if (
      repository.existsBySlugIgnoreCase(slug)
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Brand slug already exists"
    );
    BrandEntity saved = repository.saveAndFlush(mapper.toEntity(request));
    entityManager.refresh(saved);
    return mapper.toResponse(saved);
  }

  @Transactional(readOnly = true)
  @Cacheable(cacheNames = RedisCacheConfig.BRAND_BY_ID, key = "#id.toString()")
  public BrandDtos.Response get(UUID id) {
    return mapper.toResponse(find(id));
  }

  @Transactional(readOnly = true)
  public Page<BrandDtos.Response> list(Pageable pageable) {
    return repository.findAll(pageable).map(mapper::toResponse);
  }

  @CachePut(cacheNames = RedisCacheConfig.BRAND_BY_ID, key = "#id.toString()")
  public BrandDtos.Response update(UUID id, BrandDtos.UpdateRequest request) {
    BrandEntity entity = find(id);
    String slug = request.slug().trim();
    if (
      !entity.getSlug().equalsIgnoreCase(slug) &&
      repository.existsBySlugIgnoreCase(slug)
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Brand slug already exists"
    );
    mapper.update(entity, request);
    BrandEntity saved = repository.saveAndFlush(entity);
    entityManager.refresh(saved);
    return mapper.toResponse(saved);
  }

  @CacheEvict(cacheNames = RedisCacheConfig.BRAND_BY_ID, key = "#id.toString()")
  public void delete(UUID id) {
    repository.delete(find(id));
  }

  private BrandEntity find(UUID id) {
    return repository
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Brand not found: " + id
        )
      );
  }
}
