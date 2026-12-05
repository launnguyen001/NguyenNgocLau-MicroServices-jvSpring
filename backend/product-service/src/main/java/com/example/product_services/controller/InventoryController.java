package com.example.product_services.controller;

import com.example.product_services.dto.InventoryDtos;
import com.example.product_services.service.InventoryService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventories")
public class InventoryController {

  private final InventoryService service;

  public InventoryController(InventoryService s) {
    service = s;
  }

  @PostMapping
  public ResponseEntity<InventoryDtos.Response> create(
    @Valid @RequestBody InventoryDtos.CreateRequest r
  ) {
    var v = service.create(r);
    return ResponseEntity.created(
      URI.create("/api/v1/inventories/" + v.id())
    ).body(v);
  }

  @GetMapping
  public List<InventoryDtos.Response> list() {
    return service.list();
  }

  @GetMapping("/{id}")
  public InventoryDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @GetMapping("/{id}/movements")
  public List<InventoryDtos.MovementResponse> movements(@PathVariable UUID id) {
    return service.movements(id);
  }

  @PostMapping("/{id}/adjustments")
  public InventoryDtos.Response adjust(
    @PathVariable UUID id,
    @Valid @RequestBody InventoryDtos.AdjustmentRequest r
  ) {
    return service.adjust(id, r);
  }
}
