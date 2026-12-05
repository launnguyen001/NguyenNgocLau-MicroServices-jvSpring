package com.example.user_service.controller;

import com.example.user_service.dto.*;
import com.example.user_service.service.SellerAddressService;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sellers/{sellerId}/addresses")
public class SellerAddressController {

  private final SellerAddressService service;

  public SellerAddressController(SellerAddressService s) {
    service = s;
  }

  @GetMapping
  public List<SellerAddressResponse> list(@PathVariable UUID sellerId) {
    return service.list(sellerId);
  }

  @GetMapping("/{id}")
  public SellerAddressResponse get(
    @PathVariable UUID sellerId,
    @PathVariable UUID id
  ) {
    return service.get(sellerId, id);
  }

  @PostMapping
  public ResponseEntity<SellerAddressResponse> create(
    @PathVariable UUID sellerId,
    @Valid @RequestBody SellerAddressRequest r
  ) {
    var v = service.create(sellerId, r);
    return ResponseEntity.created(
      java.net.URI.create(
        "/api/v1/sellers/" + sellerId + "/addresses/" + v.id()
      )
    ).body(v);
  }

  @PutMapping("/{id}")
  public SellerAddressResponse update(
    @PathVariable UUID sellerId,
    @PathVariable UUID id,
    @Valid @RequestBody SellerAddressRequest r
  ) {
    return service.update(sellerId, id, r);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(
    @PathVariable UUID sellerId,
    @PathVariable UUID id
  ) {
    service.delete(sellerId, id);
    return ResponseEntity.noContent().build();
  }
}
