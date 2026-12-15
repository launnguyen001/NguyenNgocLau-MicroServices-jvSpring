package com.example.user_service.controller;

import com.example.user_service.dto.*;
import com.example.user_service.service.SellerAccessGuard;
import com.example.user_service.service.SellerAddressService;
import jakarta.validation.Valid;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sellers/{sellerId}/addresses")
public class SellerAddressController {
  private final SellerAddressService service;
  private final SellerAccessGuard access;
  public SellerAddressController(SellerAddressService s, SellerAccessGuard a) { service = s; access = a; }

  @GetMapping
  public List<SellerAddressResponse> list(@PathVariable UUID sellerId, @AuthenticationPrincipal Jwt jwt) {
    access.requirePermission(sellerId, jwt, "seller:addresses:read");
    return service.list(sellerId);
  }

  // Checkout may read only the shipping-origin fields; contact details remain private to seller members.
  @GetMapping("/pickup")
  public SellerPickupAddressResponse pickup(@PathVariable UUID sellerId,
      @RequestParam(required = false) UUID addressId) {
    return service.list(sellerId).stream()
      .filter(a -> a.addressType() == com.example.user_service.enums.SellerAddressType.WAREHOUSE
        || a.addressType() == com.example.user_service.enums.SellerAddressType.BUSINESS)
      .filter(a -> addressId == null || a.id().equals(addressId))
      .sorted(java.util.Comparator
        .comparing((SellerAddressResponse a) -> a.addressType() == com.example.user_service.enums.SellerAddressType.WAREHOUSE ? 0 : 1)
        .thenComparing(SellerAddressResponse::defaultAddress, java.util.Comparator.reverseOrder()))
      .findFirst()
      .map(a -> new SellerPickupAddressResponse(a.id(), a.sellerId(), a.addressType(), a.countryCode(),
        a.postalCode(), a.region(), a.city(), a.district(), a.ward(), a.addressLine1(), a.addressLine2()))
      .orElseThrow(() -> new com.example.user_service.exception.ResourceNotFoundException("Seller pickup address not found."));
  }

  @GetMapping("/{id}")
  public SellerAddressResponse get(@PathVariable UUID sellerId, @PathVariable UUID id,
      @AuthenticationPrincipal Jwt jwt) {
    access.requirePermission(sellerId, jwt, "seller:addresses:read");
    return service.get(sellerId, id);
  }

  @PostMapping
  public ResponseEntity<SellerAddressResponse> create(@PathVariable UUID sellerId,
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SellerAddressRequest r) {
    access.requirePermission(sellerId, jwt, "seller:addresses:manage");
    var v = service.create(sellerId, r);
    return ResponseEntity.created(java.net.URI.create("/api/v1/sellers/" + sellerId + "/addresses/" + v.id())).body(v);
  }

  @PutMapping("/{id}")
  public SellerAddressResponse update(@PathVariable UUID sellerId, @PathVariable UUID id,
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SellerAddressRequest r) {
    access.requirePermission(sellerId, jwt, "seller:addresses:manage");
    return service.update(sellerId, id, r);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID sellerId, @PathVariable UUID id,
      @AuthenticationPrincipal Jwt jwt) {
    access.requirePermission(sellerId, jwt, "seller:addresses:manage");
    service.delete(sellerId, id);
    return ResponseEntity.noContent().build();
  }
}
