package com.example.product_services.controller;

import com.example.product_services.dto.SkuDtos;
import com.example.product_services.service.SkuService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class SkuController {

  private final SkuService service;

  public SkuController(SkuService s) {
    service = s;
  }

  @PostMapping("/skus")
  public ResponseEntity<SkuDtos.Response> create(
    @Valid @RequestBody SkuDtos.CreateRequest r
  ) {
    var v = service.create(r);
    return ResponseEntity.created(URI.create("/api/v1/skus/" + v.id())).body(v);
  }

  @GetMapping("/skus/{id}")
  public SkuDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @GetMapping("/listings/{listingId}/skus")
  public List<SkuDtos.Response> list(@PathVariable UUID listingId) {
    return service.list(listingId);
  }

  @PutMapping("/skus/{id}")
  public SkuDtos.Response update(
    @PathVariable UUID id,
    @Valid @RequestBody SkuDtos.UpdateRequest r
  ) {
    return service.update(id, r);
  }

  @PatchMapping("/skus/{id}/warehouse")
  public SkuDtos.Response assignWarehouse(
    @PathVariable UUID id,
    @Valid @RequestBody SkuDtos.WarehouseRequest r
  ) {
    return service.assignWarehouse(id, r.warehouseAddressId());
  }

  @DeleteMapping("/skus/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
