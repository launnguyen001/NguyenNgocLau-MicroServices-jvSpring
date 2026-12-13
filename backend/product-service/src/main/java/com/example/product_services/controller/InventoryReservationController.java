package com.example.product_services.controller;

import com.example.product_services.dto.InventoryReservationDtos;
import com.example.product_services.service.InventoryReservationService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventory-reservations")
public class InventoryReservationController {

  private final InventoryReservationService service;

  public InventoryReservationController(InventoryReservationService s) {
    service = s;
  }

  @PostMapping
  public ResponseEntity<InventoryReservationDtos.Response> reserve(
    @Valid @RequestBody InventoryReservationDtos.CreateRequest r
  ) {
    var v = service.reserve(r);
    return ResponseEntity.created(
      URI.create("/api/v1/inventory-reservations/" + v.id())
    ).body(v);
  }

  @GetMapping
  public Page<InventoryReservationDtos.Response> list(
    @PageableDefault(
      size = 20,
      sort = "createdAt",
      direction = Sort.Direction.DESC
    ) Pageable p
  ) {
    return service.list(p);
  }

  @GetMapping("/{id}")
  public InventoryReservationDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PostMapping("/{id}/release")
  public InventoryReservationDtos.Response release(@PathVariable UUID id) {
    return service.release(id);
  }

  @PostMapping("/{id}/commit")
  public InventoryReservationDtos.Response commit(@PathVariable UUID id) {
    return service.commit(id);
  }
}
