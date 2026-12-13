package com.example.user_service.controller;

import com.example.user_service.enums.MembershipStatus;
import com.example.user_service.repository.SellerMembershipRepository;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sellers/{sellerId}/members")
public class SellerMembershipController {
  private final SellerMembershipRepository memberships;
  public SellerMembershipController(SellerMembershipRepository memberships) { this.memberships = memberships; }

  // Product Service checks membership for the authenticated actor only; no arbitrary user-ID probing.
  @GetMapping("/{userId}/active")
  public boolean isActiveMember(@PathVariable UUID sellerId, @PathVariable UUID userId,
      @AuthenticationPrincipal Jwt jwt) {
    boolean admin = jwt.getClaimAsStringList("roles") != null &&
      jwt.getClaimAsStringList("roles").contains("ADMIN");
    if (!admin && !UUID.fromString(jwt.getSubject()).equals(userId))
      throw new AccessDeniedException("A user may only query their own seller membership.");
    return memberships.existsBySellerProfile_IdAndUser_IdAndMembershipStatus(
      sellerId, userId, MembershipStatus.ACTIVE);
  }
}
