package com.example.user_service.service;

import com.example.user_service.entity.SellerMembershipId;
import com.example.user_service.enums.MembershipRole;
import com.example.user_service.enums.MembershipStatus;
import com.example.user_service.enums.SellerAccountStatus;
import com.example.user_service.repository.SellerMembershipRepository;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SellerAccessGuard {
  private final SellerMembershipRepository memberships;
  public SellerAccessGuard(SellerMembershipRepository memberships) { this.memberships = memberships; }

  public boolean isAdmin(Jwt jwt) {
    return jwt.getClaimAsStringList("roles") != null &&
      jwt.getClaimAsStringList("roles").contains("ADMIN");
  }

  @Transactional(readOnly = true)
  public MembershipRole requireMember(UUID sellerId, Jwt jwt) {
    if (isAdmin(jwt)) return MembershipRole.OWNER;
    UUID userId = UUID.fromString(jwt.getSubject());
    var membership = memberships.findById(new SellerMembershipId(sellerId, userId))
      .orElseThrow(() -> new AccessDeniedException("Active seller membership is required."));
    if (membership.getMembershipStatus() != MembershipStatus.ACTIVE) {
      throw new AccessDeniedException("Active seller membership is required.");
    }
    SellerAccountStatus status = membership.getSellerProfile().getAccountStatus();
    if (status == SellerAccountStatus.SUSPENDED || status == SellerAccountStatus.CLOSED) {
      throw new AccessDeniedException("Seller account is not operational.");
    }
    return membership.getMemberRole();
  }

  public void requireOwnerOrManager(UUID sellerId, Jwt jwt) {
    MembershipRole role = requireMember(sellerId, jwt);
    if (!isAdmin(jwt) && role != MembershipRole.OWNER && role != MembershipRole.MANAGER) {
      throw new AccessDeniedException("OWNER or MANAGER membership is required.");
    }
  }
}
