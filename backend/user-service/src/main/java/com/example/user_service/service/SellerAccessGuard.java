package com.example.user_service.service;

import com.example.user_service.entity.SellerMembershipId;
import com.example.user_service.enums.MembershipRole;
import com.example.user_service.enums.MembershipStatus;
import com.example.user_service.enums.SellerAccountStatus;
import com.example.user_service.repository.SellerMembershipRepository;
import java.util.HashSet;
import java.util.Set;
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
    return jwt.getClaimAsStringList("roles") != null && jwt.getClaimAsStringList("roles").contains("ADMIN");
  }

  @Transactional(readOnly = true)
  public MembershipRole requireMember(UUID sellerId, Jwt jwt) {
    if (jwt == null) {
      throw new AccessDeniedException("An authenticated user is required for seller access.");
    }
    if (isAdmin(jwt)) return MembershipRole.OWNER;
    var membership = memberships.findById(new SellerMembershipId(sellerId, UUID.fromString(jwt.getSubject())))
      .orElseThrow(() -> new AccessDeniedException("Active seller membership is required."));
    if (membership.getMembershipStatus() != MembershipStatus.ACTIVE
        || membership.getUser().getAccountStatus() != com.example.user_service.enums.AccountStatus.ACTIVE)
      throw new AccessDeniedException("Active seller membership and user account are required.");
    SellerAccountStatus status = membership.getSellerProfile().getAccountStatus();
    if (status == SellerAccountStatus.SUSPENDED || status == SellerAccountStatus.CLOSED)
      throw new AccessDeniedException("Seller account is not operational.");
    return membership.getMemberRole();
  }

  @Transactional(readOnly = true)
  public void requirePermission(UUID sellerId, Jwt jwt, String permission) {
    if (isAdmin(jwt)) return;
    MembershipRole role = requireMember(sellerId, jwt);
    Set<String> staff = Set.of("listing:read", "inventory:read", "order:read", "order:manage",
      "shipping:read", "shipping:manage", "review:read");
    Set<String> manager = Set.of("seller:members:read", "seller:members:invite", "seller:profile:manage",
      "seller:addresses:read", "seller:addresses:manage", "seller:payouts:read",
      "listing:read", "listing:manage", "sku:manage", "inventory:read", "inventory:adjust",
      "order:read", "order:manage", "shipping:read", "shipping:manage", "review:read");
    Set<String> owner = new HashSet<>(manager);
    owner.addAll(Set.of("seller:members:manage", "seller:ownership:transfer", "seller:payouts:manage"));
    Set<String> allowed = switch (role) { case OWNER -> owner; case MANAGER -> manager; case STAFF -> staff; };
    if (!allowed.contains(permission)) throw new AccessDeniedException("Seller permission required: " + permission);
  }

  public void requireOwnerOrManager(UUID sellerId, Jwt jwt) {
    requirePermission(sellerId, jwt, "seller:addresses:manage");
  }
}
