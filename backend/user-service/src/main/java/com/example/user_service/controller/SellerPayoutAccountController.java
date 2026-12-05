package com.example.user_service.controller;

import com.example.user_service.dto.*;
import com.example.user_service.service.PayoutAccountService;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sellers/{sellerId}/payout-accounts")
public class SellerPayoutAccountController {

  private final PayoutAccountService service;

  public SellerPayoutAccountController(PayoutAccountService s) {
    service = s;
  }

  @GetMapping
  public List<PayoutAccountResponse> list(@PathVariable UUID sellerId) {
    return service.list(sellerId);
  }

  @GetMapping("/{id}")
  public PayoutAccountResponse get(
    @PathVariable UUID sellerId,
    @PathVariable UUID id
  ) {
    return service.get(sellerId, id);
  }

  @PostMapping
  public ResponseEntity<PayoutAccountResponse> create(
    @PathVariable UUID sellerId,
    @Valid @RequestBody PayoutAccountRequest r
  ) {
    var v = service.create(sellerId, r);
    return ResponseEntity.created(
      java.net.URI.create(
        "/api/v1/sellers/" + sellerId + "/payout-accounts/" + v.id()
      )
    ).body(v);
  }

  @PutMapping("/{id}")
  public PayoutAccountResponse update(
    @PathVariable UUID sellerId,
    @PathVariable UUID id,
    @Valid @RequestBody PayoutAccountRequest r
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
