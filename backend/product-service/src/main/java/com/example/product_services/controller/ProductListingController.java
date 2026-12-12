package com.example.product_services.controller;

import com.example.product_services.dto.ProductListingDtos;
import com.example.product_services.service.ProductListingService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/listings")
public class ProductListingController {

  private final ProductListingService service;

  public ProductListingController(ProductListingService service) {
    this.service = service;
  }

  @PostMapping
  public ResponseEntity<ProductListingDtos.Response> create(
    @Valid @RequestBody ProductListingDtos.CreateRequest r
  ) {
    var v = service.create(r);
    return ResponseEntity.created(
      URI.create("/api/v1/listings/" + v.id())
    ).body(v);
  }

  @GetMapping
  public Page<ProductListingDtos.Response> list(
    @PageableDefault(
      size = 20,
      sort = "createdAt",
      direction = Sort.Direction.DESC
    ) Pageable p
  ) {
    return service.list(p);
  }

  @GetMapping("/mine")
  public Page<ProductListingDtos.Response> mine(
    @PageableDefault(
      size = 20,
      sort = "createdAt",
      direction = Sort.Direction.DESC
    ) Pageable p
  ) {
    return service.listMine(p);
  }

  @GetMapping("/{id}")
  public ProductListingDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PutMapping("/{id}")
  public ProductListingDtos.Response update(
    @PathVariable UUID id,
    @Valid @RequestBody ProductListingDtos.UpdateRequest r
  ) {
    return service.update(id, r);
  }

  @PatchMapping("/{id}/status")
  public ProductListingDtos.Response updateStatus(
    @PathVariable UUID id,
    @Valid @RequestBody ProductListingDtos.StatusRequest request
  ) {
    return service.updateStatus(id, request);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
