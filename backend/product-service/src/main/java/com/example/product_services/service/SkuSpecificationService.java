package com.example.product_services.service;

import com.example.product_services.document.SkuSpecificationDocument;
import com.example.product_services.dto.SkuSpecificationDtos;
import com.example.product_services.mapper.SkuSpecificationMapper;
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

  public SkuSpecificationService(
      SkuSpecificationRepository specifications,
      SkuRepository skus,
      SkuSpecificationMapper mapper) {
    this.specifications = specifications;
    this.skus = skus;
    this.mapper = mapper;
  }

  public SkuSpecificationDtos.Response create(
      UUID skuId, SkuSpecificationDtos.UpsertRequest request) {
    ensureSkuExists(skuId);
    String id = skuId.toString();
    if (specifications.existsById(id)) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Specifications already exist for SKU: " + skuId);
    }
    Instant now = Instant.now();
    SkuSpecificationDocument document = mapper.toDocument(skuId, request);
    document.setCreatedAt(now);
    document.setUpdatedAt(now);
    return mapper.toResponse(specifications.save(document));
  }

  public SkuSpecificationDtos.Response get(UUID skuId) {
    return mapper.toResponse(find(skuId));
  }

  public SkuSpecificationDtos.Response update(
      UUID skuId, SkuSpecificationDtos.UpsertRequest request) {
    SkuSpecificationDocument document = find(skuId);
    document.setAttributes(request.attributes());
    if (request.schemaVersion() != null && !request.schemaVersion().isBlank()) {
      document.setSchemaVersion(request.schemaVersion().trim());
    }
    document.setUpdatedAt(Instant.now());
    return mapper.toResponse(specifications.save(document));
  }

  public void delete(UUID skuId) {
    specifications.delete(find(skuId));
  }

  private SkuSpecificationDocument find(UUID skuId) {
    ensureSkuExists(skuId);
    return specifications.findById(skuId.toString())
        .orElseThrow(() -> new ResponseStatusException(
            HttpStatus.NOT_FOUND, "SKU specifications not found: " + skuId));
  }

  private void ensureSkuExists(UUID skuId) {
    if (!skus.existsById(skuId)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU not found: " + skuId);
    }
  }
}
