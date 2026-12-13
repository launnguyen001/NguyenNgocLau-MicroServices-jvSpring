package com.example.user_service.controller;

import com.example.user_service.entity.SellerMembershipId;
import com.example.user_service.enums.MembershipStatus;
import com.example.user_service.enums.SellerAccountStatus;
import com.example.user_service.repository.SellerMembershipRepository;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sellers/{sellerId}/members")
public class SellerMembershipController {
  private final SellerMembershipRepository memberships;
  public SellerMembershipController(SellerMembershipRepository memberships) { this.memberships = memberships; }

  @GetMapping("/{userId}/active")
  @Transactional(readOnly = true)
  public boolean isActiveMember(@PathVariable UUID sellerId, @PathVariable UUID userId,
      @AuthenticationPrincipal Jwt jwt) {
    boolean admin = jwt.getClaimAsStringList("roles") != null &&
      jwt.getClaimAsStringList("roles").contains("ADMIN");
    if (!admin && !UUID.fromString(jwt.getSubject()).equals(userId))
      throw new AccessDeniedException("A user may only query their own seller membership.");
    return memberships.findById(new SellerMembershipId(sellerId, userId))
      .filter(m -> m.getMembershipStatus() == MembershipStatus.ACTIVE)
      .filter(m -> m.getSellerProfile().getAccountStatus() != SellerAccountStatus.SUSPENDED
        && m.getSellerProfile().getAccountStatus() != SellerAccountStatus.CLOSED)
      .isPresent();
  }
}
