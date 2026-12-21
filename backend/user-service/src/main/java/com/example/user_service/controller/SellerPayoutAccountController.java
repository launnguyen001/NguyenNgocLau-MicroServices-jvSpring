package com.example.user_service.controller;

import com.example.user_service.dto.*;
import com.example.user_service.service.PayoutAccountService;
import com.example.user_service.service.SellerAccessGuard;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sellers/{sellerId}/payout-accounts")
public class SellerPayoutAccountController {
  private final PayoutAccountService service;
  private final SellerAccessGuard access;
  public SellerPayoutAccountController(PayoutAccountService s, SellerAccessGuard a) { service = s; access = a; }

  @GetMapping
  public List<PayoutAccountResponse> list(@PathVariable UUID sellerId, @AuthenticationPrincipal Jwt jwt) {
    access.requirePermission(sellerId, jwt, "seller:payouts:read");
    return service.list(sellerId);
  }

  @GetMapping("/{id}")
  public PayoutAccountResponse get(@PathVariable UUID sellerId, @PathVariable UUID id,
      @AuthenticationPrincipal Jwt jwt) {
    access.requirePermission(sellerId, jwt, "seller:payouts:read");
    return service.get(sellerId, id);
  }

  @PostMapping
  public ResponseEntity<PayoutAccountResponse> create(@PathVariable UUID sellerId,
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PayoutAccountRequest r) {
    access.requirePermission(sellerId, jwt, "seller:payouts:manage");
    var v = service.create(sellerId, r);
    return ResponseEntity.created(java.net.URI.create("/api/v1/sellers/" + sellerId + "/payout-accounts/" + v.id())).body(v);
  }

  @PutMapping("/{id}")
  public PayoutAccountResponse update(@PathVariable UUID sellerId, @PathVariable UUID id,
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PayoutAccountRequest r) {
    access.requirePermission(sellerId, jwt, "seller:payouts:manage");
    return service.update(sellerId, id, r);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID sellerId, @PathVariable UUID id,
      @AuthenticationPrincipal Jwt jwt) {
    access.requirePermission(sellerId, jwt, "seller:payouts:manage");
    service.delete(sellerId, id);
    return ResponseEntity.noContent().build();
  }
}
