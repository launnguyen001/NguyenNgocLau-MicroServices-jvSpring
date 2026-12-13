package com.example.product_services.controller;

import com.example.product_services.dto.BrandDtos;
import com.example.product_services.service.BrandService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/brands")
public class BrandController {

  private final BrandService service;

  public BrandController(BrandService service) {
    this.service = service;
  }

  @PostMapping
  public ResponseEntity<BrandDtos.Response> create(
    @Valid @RequestBody BrandDtos.CreateRequest r
  ) {
    var result = service.create(r);
    return ResponseEntity.created(
      URI.create("/api/v1/brands/" + result.id())
    ).body(result);
  }

  @GetMapping
  public Page<BrandDtos.Response> list(
    @PageableDefault(
      size = 20,
      sort = "createdAt",
      direction = Sort.Direction.DESC
    ) Pageable pageable
  ) {
    return service.list(pageable);
  }

  @GetMapping("/{id}")
  public BrandDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PutMapping("/{id}")
  public BrandDtos.Response update(
    @PathVariable UUID id,
    @Valid @RequestBody BrandDtos.UpdateRequest r
  ) {
    return service.update(id, r);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
