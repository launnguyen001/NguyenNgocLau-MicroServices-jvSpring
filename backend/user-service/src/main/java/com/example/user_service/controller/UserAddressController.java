package com.example.user_service.controller;

import com.example.user_service.dto.*;
import com.example.user_service.service.UserAddressService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

// Legacy administrative address routes. Customers use /api/v1/me/addresses.
@RestController
@RequestMapping("/api/v1/users/{userId}/addresses")
@PreAuthorize("hasRole('ADMIN')")
public class UserAddressController {
  private final UserAddressService service;
  public UserAddressController(UserAddressService s) { service = s; }

  @GetMapping
  public List<UserAddressResponse> list(@PathVariable UUID userId) { return service.list(userId); }

  @GetMapping("/{id}")
  public UserAddressResponse get(@PathVariable UUID userId, @PathVariable UUID id) {
    return service.get(userId, id);
  }

  @PostMapping
  public ResponseEntity<UserAddressResponse> create(@PathVariable UUID userId,
      @Valid @RequestBody AddressRequest r) {
    var v = service.create(userId, r);
    return ResponseEntity.created(java.net.URI.create("/api/v1/users/" + userId + "/addresses/" + v.id())).body(v);
  }

  @PutMapping("/{id}")
  public UserAddressResponse update(@PathVariable UUID userId, @PathVariable UUID id,
      @Valid @RequestBody AddressRequest r) {
    return service.update(userId, id, r);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID userId, @PathVariable UUID id) {
    service.delete(userId, id);
    return ResponseEntity.noContent().build();
  }
}
