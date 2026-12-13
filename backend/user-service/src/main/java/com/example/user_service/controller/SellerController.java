package com.example.user_service.controller;

import com.example.user_service.dto.*;
import com.example.user_service.service.SellerService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sellers")
public class SellerController {

  private final SellerService service;

  public SellerController(SellerService s) {
    service = s;
  }

  @PostMapping
  public ResponseEntity<SellerResponse> create(
    @Valid @RequestBody SellerCreateRequest r
  ) {
    var v = service.create(r);
    return ResponseEntity.created(
      java.net.URI.create("/api/v1/sellers/" + v.id())
    ).body(v);
  }

  @GetMapping
  public Page<SellerPublicResponse> list(
    @PageableDefault(
      size = 20,
      sort = "createdAt",
      direction = Sort.Direction.DESC
    ) Pageable p
  ) {
    return service.list(p).map(SellerPublicResponse::from);
  }

  @GetMapping("/{id}")
  public SellerPublicResponse get(@PathVariable UUID id) {
    return SellerPublicResponse.from(service.get(id));
  }

  @PutMapping("/{id}")
  public SellerResponse update(
    @PathVariable UUID id,
    @Valid @RequestBody SellerUpdateRequest r
  ) {
    return service.update(id, r);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> close(@PathVariable UUID id) {
    service.close(id);
    return ResponseEntity.noContent().build();
  }
}
