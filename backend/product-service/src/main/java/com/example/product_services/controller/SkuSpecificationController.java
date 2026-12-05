package com.example.product_services.controller;

import com.example.product_services.dto.SkuSpecificationDtos;
import com.example.product_services.service.SkuSpecificationService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/skus/{skuId}/specifications")
public class SkuSpecificationController {

  private final SkuSpecificationService service;

  public SkuSpecificationController(SkuSpecificationService service) {
    this.service = service;
  }

  @PostMapping
  public ResponseEntity<SkuSpecificationDtos.Response> create(
    @PathVariable UUID skuId,
    @Valid @RequestBody SkuSpecificationDtos.UpsertRequest request
  ) {
    var response = service.create(skuId, request);
    return ResponseEntity.created(
      URI.create("/api/v1/skus/" + skuId + "/specifications")
    ).body(response);
  }

  @GetMapping
  public SkuSpecificationDtos.Response get(@PathVariable UUID skuId) {
    return service.get(skuId);
  }

  @PutMapping
  public SkuSpecificationDtos.Response update(
    @PathVariable UUID skuId,
    @Valid @RequestBody SkuSpecificationDtos.UpsertRequest request
  ) {
    return service.update(skuId, request);
  }

  @DeleteMapping
  public ResponseEntity<Void> delete(@PathVariable UUID skuId) {
    service.delete(skuId);
    return ResponseEntity.noContent().build();
  }
}
