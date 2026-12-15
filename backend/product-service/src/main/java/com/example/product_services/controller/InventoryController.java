package com.example.product_services.controller;

import com.example.product_services.dto.InventoryDtos;
import com.example.product_services.service.InventoryService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventories")
public class InventoryController {

  private final InventoryService service;

  public InventoryController(InventoryService service) { this.service = service; }

  @PostMapping
  public ResponseEntity<InventoryDtos.Response> create(@Valid @RequestBody InventoryDtos.CreateRequest request) {
    var response = service.create(request);
    return ResponseEntity.created(URI.create("/api/v1/inventories/" + response.id())).body(response);
  }

  @GetMapping("/mine")
  public List<InventoryDtos.Response> mine() { return service.listMine(); }

  @GetMapping
  public List<InventoryDtos.Response> list() { return service.list(); }

  @GetMapping("/by-sku/{skuId}")
  public InventoryDtos.Response bySkuId(@PathVariable UUID skuId) { return service.getBySkuId(skuId); }

  @GetMapping("/{id}")
  public InventoryDtos.Response get(@PathVariable UUID id) { return service.get(id); }

  @GetMapping("/{id}/movements")
  public List<InventoryDtos.MovementResponse> movements(@PathVariable UUID id) {
    return service.movements(id);
  }

  @PostMapping("/{id}/adjustments")
  public InventoryDtos.Response adjust(
    @PathVariable UUID id,
    @Valid @RequestBody InventoryDtos.AdjustmentRequest request
  ) { return service.adjust(id, request); }
}
