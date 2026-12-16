package com.example.user_service.controller;

import com.example.user_service.dto.PayoutAccountResponse;
import com.example.user_service.dto.PayoutReviewRequest;
import com.example.user_service.enums.PayoutVerificationStatus;
import com.example.user_service.service.PayoutAccountService;
import com.example.user_service.service.SellerAccessGuard;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/payout-accounts")
public class AdminPayoutAccountController {
  private final PayoutAccountService service;
  private final SellerAccessGuard access;

  public AdminPayoutAccountController(PayoutAccountService service, SellerAccessGuard access) {
    this.service = service;
    this.access = access;
  }

  @GetMapping
  public List<PayoutAccountResponse> list(@RequestParam(defaultValue = "PENDING")
      PayoutVerificationStatus status, @AuthenticationPrincipal Jwt jwt) {
    requireAdmin(jwt);
    return service.listForAdmin(status);
  }

  @PatchMapping("/{id}/verification")
  public PayoutAccountResponse review(@PathVariable UUID id,
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PayoutReviewRequest request) {
    requireAdmin(jwt);
    return service.review(id, request.verificationStatus(), request.note(),
      UUID.fromString(jwt.getSubject()));
  }

  private void requireAdmin(Jwt jwt) {
    if (jwt == null || !access.isAdmin(jwt)) {
      throw new AccessDeniedException("Only ADMIN can review payout accounts.");
    }
  }
}
