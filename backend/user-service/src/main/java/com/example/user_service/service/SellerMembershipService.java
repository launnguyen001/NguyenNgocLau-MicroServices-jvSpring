package com.example.user_service.service;

import com.example.user_service.event.outbox.UserDomainEventOutbox;

import com.example.user_service.dto.SellerMembershipDtos;
import com.example.user_service.entity.*;
import com.example.user_service.enums.*;
import com.example.user_service.exception.*;
import com.example.user_service.repository.*;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SellerMembershipService {
  private final SellerMembershipRepository memberships;
  private final SellerProfileRepository sellers;
  private final UserRepository users;
  private final JdbcTemplate jdbc;
  private final UserDomainEventOutbox eventOutbox;

  public SellerMembershipService(SellerMembershipRepository memberships, SellerProfileRepository sellers,
      UserRepository users, JdbcTemplate jdbc, UserDomainEventOutbox eventOutbox) {
    this.memberships = memberships;
    this.sellers = sellers;
    this.users = users;
    this.jdbc = jdbc;
    this.eventOutbox = eventOutbox;
  }

  @Transactional(readOnly = true)
  public List<SellerMembershipDtos.MyMembershipResponse> mine(UUID userId) {
    return memberships.findAllByUser_Id(userId).stream()
      .filter(m -> m.getMembershipStatus() == MembershipStatus.ACTIVE)
      .map(m -> new SellerMembershipDtos.MyMembershipResponse(
        m.getSellerProfile().getId(), m.getSellerProfile().getSlug(),
        m.getSellerProfile().getDisplayName(), m.getSellerProfile().getAccountStatus().name(),
        m.getSellerProfile().getVerificationStatus().name(), m.getMemberRole(), m.getMembershipStatus()))
      .toList();
  }


  @Transactional(readOnly = true)
  public List<SellerMembershipDtos.MyMembershipResponse> invitations(UUID userId) {
    return memberships.findAllByUser_IdAndMembershipStatus(userId, MembershipStatus.INVITED)
      .stream().map(m -> new SellerMembershipDtos.MyMembershipResponse(
        m.getSellerProfile().getId(), m.getSellerProfile().getSlug(),
        m.getSellerProfile().getDisplayName(), m.getSellerProfile().getAccountStatus().name(),
        m.getSellerProfile().getVerificationStatus().name(), m.getMemberRole(), m.getMembershipStatus()))
      .toList();
  }

  @Transactional(readOnly = true)
  public List<SellerMembershipDtos.MemberResponse> list(UUID sellerId, UUID actorId) {
    requireManager(sellerId, actorId);
    return memberships.findAllBySellerProfile_Id(sellerId).stream().map(this::response).toList();
  }

  public SellerMembershipDtos.MemberResponse invite(UUID sellerId, UUID actorId,
      SellerMembershipDtos.InviteRequest request) {
    MembershipRole actorRole = requireManager(sellerId, actorId);
    if (request.role() == MembershipRole.OWNER)
      throw new ConflictException("Use ownership transfer to assign an OWNER.");
    if (actorRole == MembershipRole.MANAGER && request.role() != MembershipRole.STAFF)
      throw new ConflictException("MANAGER may invite STAFF only.");
    var seller = requireOperationalSeller(sellerId);
    if ((request.email() == null || request.email().isBlank())
        && (request.phoneE164() == null || request.phoneE164().isBlank()))
      throw new ConflictException("Provide an email address or E.164 phone number.");
    UserEntity target = request.email() != null && !request.email().isBlank()
      ? users.findByEmailIgnoreCase(request.email().trim().toLowerCase(Locale.ROOT))
          .orElseThrow(() -> new ResourceNotFoundException("An existing user with this email is required."))
      : users.findByPhoneE164(request.phoneE164().trim())
          .orElseThrow(() -> new ResourceNotFoundException("An existing user with this phone is required."));
    if (target.getAccountStatus() != AccountStatus.ACTIVE)
      throw new ConflictException("The invited user account is not active.");

    SellerMembershipId id = new SellerMembershipId(sellerId, target.getId());
    SellerMembershipEntity membership = memberships.findById(id).orElse(null);
    if (membership != null && membership.getMembershipStatus() == MembershipStatus.ACTIVE)
      throw new ConflictException("User is already an active member of this seller.");
    if (membership == null) {
      membership = new SellerMembershipEntity();
      membership.setId(id);
      membership.setSellerProfile(seller);
      membership.setUser(target);
    }
    membership.setMemberRole(request.role());
    membership.setMembershipStatus(MembershipStatus.INVITED);
    membership.setInvitedBy(users.findById(actorId).orElseThrow());
    SellerMembershipEntity saved = memberships.save(membership);
    eventOutbox.enqueue("seller.membership.invited.v1", "SELLER", sellerId,
      Map.of("sellerId", sellerId, "userId", target.getId(), "role", request.role().name()),
      Map.of("type", "USER", "userId", target.getId()));
    return response(saved);
  }

  public SellerMembershipDtos.MemberResponse accept(UUID sellerId, UUID userId) {
    SellerMembershipEntity membership = memberships.findById(new SellerMembershipId(sellerId, userId))
      .orElseThrow(() -> new ResourceNotFoundException("Seller invitation not found."));
    if (membership.getMembershipStatus() != MembershipStatus.INVITED)
      throw new ConflictException("There is no pending invitation to accept.");
    if (membership.getUser().getAccountStatus() != AccountStatus.ACTIVE)
      throw new ConflictException("User account is not active.");
    requireOperationalSeller(sellerId);
    membership.setMembershipStatus(MembershipStatus.ACTIVE);
    UUID inviterId = membership.getInvitedByUserId();
    SellerMembershipEntity saved = memberships.save(membership);
    syncSellerRole(userId);
    if (inviterId != null) eventOutbox.enqueue("seller.membership.accepted.v1", "SELLER", sellerId,
      Map.of("sellerId", sellerId, "userId", userId),
      Map.of("type", "USER", "userId", inviterId));
    return response(saved);
  }

  public SellerMembershipDtos.MemberResponse changeRole(UUID sellerId, UUID actorId, UUID targetId,
      SellerMembershipDtos.RoleRequest request) {
    requireOwner(sellerId, actorId);
    if (request.role() == MembershipRole.OWNER)
      throw new ConflictException("Use ownership transfer to assign an OWNER.");
    SellerMembershipEntity target = findMembership(sellerId, targetId);
    if (target.getMemberRole() == MembershipRole.OWNER)
      throw new ConflictException("The current OWNER can only be changed by ownership transfer.");
    if (target.getMembershipStatus() == MembershipStatus.REMOVED)
      throw new ConflictException("Re-invite this user before changing their role.");
    MembershipRole previousRole = target.getMemberRole();
    target.setMemberRole(request.role());
    SellerMembershipEntity saved = memberships.save(target);
    if (previousRole != request.role()) eventOutbox.enqueue("seller.membership.role-changed.v1", "SELLER", sellerId,
      Map.of("sellerId", sellerId, "userId", targetId, "role", request.role().name()),
      Map.of("type", "USER", "userId", targetId));
    return response(saved);
  }

  public SellerMembershipDtos.MemberResponse changeStatus(UUID sellerId, UUID actorId, UUID targetId,
      SellerMembershipDtos.StatusRequest request) {
    MembershipRole actorRole = requireManager(sellerId, actorId);
    SellerMembershipEntity target = findMembership(sellerId, targetId);
    if (target.getMemberRole() == MembershipRole.OWNER)
      throw new ConflictException("OWNER membership cannot be suspended or removed.");
    if (actorRole == MembershipRole.MANAGER && target.getMemberRole() != MembershipRole.STAFF)
      throw new org.springframework.security.access.AccessDeniedException("MANAGER may manage STAFF only.");
    if (!Set.of(MembershipStatus.ACTIVE, MembershipStatus.SUSPENDED).contains(target.getMembershipStatus()))
      throw new ConflictException("Invitations must be accepted by the invited user before activation.");
    if (!Set.of(MembershipStatus.ACTIVE, MembershipStatus.SUSPENDED).contains(request.status()))
      throw new ConflictException("Status must be ACTIVE or SUSPENDED. Use DELETE to remove a member.");
    MembershipStatus previousStatus = target.getMembershipStatus();
    target.setMembershipStatus(request.status());
    SellerMembershipEntity saved = memberships.save(target);
    syncSellerRole(targetId);
    if (previousStatus != request.status()) {
      String eventType = request.status() == MembershipStatus.SUSPENDED
        ? "seller.membership.suspended.v1" : "seller.membership.reactivated.v1";
      eventOutbox.enqueue(eventType, "SELLER", sellerId,
        Map.of("sellerId", sellerId, "userId", targetId, "status", request.status().name()),
        Map.of("type", "USER", "userId", targetId));
    }
    return response(saved);
  }

  public void remove(UUID sellerId, UUID actorId, UUID targetId) {
    MembershipRole actorRole = requireManager(sellerId, actorId);
    SellerMembershipEntity target = findMembership(sellerId, targetId);
    if (target.getMemberRole() == MembershipRole.OWNER)
      throw new ConflictException("Transfer ownership before removing the OWNER.");
    if (actorRole == MembershipRole.MANAGER && target.getMemberRole() != MembershipRole.STAFF)
      throw new org.springframework.security.access.AccessDeniedException("MANAGER may remove STAFF only.");
    if (target.getMembershipStatus() == MembershipStatus.REMOVED) return;
    target.setMembershipStatus(MembershipStatus.REMOVED);
    memberships.save(target);
    syncSellerRole(targetId);
    eventOutbox.enqueue("seller.membership.removed.v1", "SELLER", sellerId,
      Map.of("sellerId", sellerId, "userId", targetId),
      Map.of("type", "USER", "userId", targetId));
  }

  public SellerMembershipDtos.MemberResponse transferOwnership(UUID sellerId, UUID actorId, UUID targetId) {
    requireOwner(sellerId, actorId);
    if (actorId.equals(targetId)) throw new ConflictException("The current OWNER already owns this seller.");
    SellerMembershipEntity current = findMembership(sellerId, actorId);
    SellerMembershipEntity target = findMembership(sellerId, targetId);
    if (target.getMembershipStatus() != MembershipStatus.ACTIVE)
      throw new ConflictException("Ownership can only be transferred to an ACTIVE member.");
    current.setMemberRole(MembershipRole.MANAGER);
    memberships.saveAndFlush(current);
    target.setMemberRole(MembershipRole.OWNER);
    SellerMembershipEntity saved = memberships.save(target);
    syncSellerRole(actorId);
    syncSellerRole(targetId);
    Map<String,Object> transfer = Map.of("sellerId", sellerId, "previousOwnerId", actorId, "newOwnerId", targetId);
    eventOutbox.enqueue("seller.ownership.transferred.v1", "SELLER", sellerId, transfer,
      Map.of("type", "USER", "userId", actorId));
    eventOutbox.enqueue("seller.ownership.transferred.v1", "SELLER", sellerId, transfer,
      Map.of("type", "USER", "userId", targetId));
    return response(saved);
  }

  @Transactional(readOnly = true)
  public boolean hasPermission(UUID sellerId, UUID userId, String permission) {
    SellerMembershipEntity m = memberships.findById(new SellerMembershipId(sellerId, userId)).orElse(null);
    if (m == null || m.getMembershipStatus() != MembershipStatus.ACTIVE
        || m.getUser().getAccountStatus() != AccountStatus.ACTIVE) return false;
    SellerAccountStatus sellerStatus = m.getSellerProfile().getAccountStatus();
    if (sellerStatus == SellerAccountStatus.SUSPENDED || sellerStatus == SellerAccountStatus.CLOSED) return false;
    return permissions(m.getMemberRole()).contains(permission);
  }

  private Set<String> permissions(MembershipRole role) {
    Set<String> staff = Set.of("listing:read", "inventory:read", "order:read", "order:manage",
      "shipping:read", "shipping:manage", "review:read");
    Set<String> manager = Set.of("seller:members:read", "seller:members:invite", "seller:profile:manage",
      "seller:addresses:read", "seller:addresses:manage", "seller:payouts:read",
      "listing:read", "listing:manage", "product:submit", "sku:manage", "inventory:read", "inventory:adjust",
      "order:read", "order:manage", "shipping:read", "shipping:manage", "review:read");
    Set<String> owner = new HashSet<>(manager);
    owner.addAll(Set.of("seller:members:manage", "seller:ownership:transfer", "seller:payouts:manage"));
    return switch (role) {
      case OWNER -> owner;
      case MANAGER -> manager;
      case STAFF -> staff;
    };
  }

  private MembershipRole requireManager(UUID sellerId, UUID actorId) {
    SellerMembershipEntity actor = activeMembership(sellerId, actorId);
    if (actor.getMemberRole() != MembershipRole.OWNER && actor.getMemberRole() != MembershipRole.MANAGER)
      throw new org.springframework.security.access.AccessDeniedException("OWNER or MANAGER membership is required.");
    return actor.getMemberRole();
  }

  private void requireOwner(UUID sellerId, UUID actorId) {
    if (activeMembership(sellerId, actorId).getMemberRole() != MembershipRole.OWNER)
      throw new org.springframework.security.access.AccessDeniedException("OWNER membership is required.");
  }

  private SellerMembershipEntity activeMembership(UUID sellerId, UUID userId) {
    SellerMembershipEntity m = findMembership(sellerId, userId);
    if (m.getMembershipStatus() != MembershipStatus.ACTIVE || m.getUser().getAccountStatus() != AccountStatus.ACTIVE)
      throw new org.springframework.security.access.AccessDeniedException("Active membership and user account are required.");
    requireOperationalSeller(sellerId);
    return m;
  }

  private SellerMembershipEntity findMembership(UUID sellerId, UUID userId) {
    return memberships.findById(new SellerMembershipId(sellerId, userId))
      .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Seller membership is required."));
  }

  private SellerProfileEntity requireOperationalSeller(UUID sellerId) {
    SellerProfileEntity seller = sellers.findById(sellerId)
      .orElseThrow(() -> new ResourceNotFoundException("Seller not found."));
    if (seller.getAccountStatus() == SellerAccountStatus.SUSPENDED || seller.getAccountStatus() == SellerAccountStatus.CLOSED)
      throw new ConflictException("Seller account is not operational.");
    return seller;
  }

  public void suspendAllForUser(UUID userId) {
    memberships.findAllByUser_Id(userId).stream()
      .filter(m -> m.getMembershipStatus() == MembershipStatus.ACTIVE)
      .forEach(m -> m.setMembershipStatus(MembershipStatus.SUSPENDED));
    memberships.flush();
    syncSellerRole(userId);
  }

  private void syncSellerRole(UUID userId) {
    boolean userActive = users.findById(userId)
      .filter(user -> user.getAccountStatus() == AccountStatus.ACTIVE).isPresent();
    boolean hasActiveSeller = userActive && memberships.findAllByUser_Id(userId).stream()
      .anyMatch(m -> m.getMembershipStatus() == MembershipStatus.ACTIVE
        && m.getSellerProfile().getAccountStatus() != SellerAccountStatus.SUSPENDED
        && m.getSellerProfile().getAccountStatus() != SellerAccountStatus.CLOSED);
    if (hasActiveSeller) {
      jdbc.update("""
        INSERT INTO user_roles (user_id, role_id)
        SELECT ?, id FROM roles WHERE role_code = 'SELLER'
        ON CONFLICT (user_id, role_id) DO NOTHING
        """, userId);
    } else {
      jdbc.update("""
        DELETE FROM user_roles
        WHERE user_id = ? AND role_id = (SELECT id FROM roles WHERE role_code = 'SELLER')
        """, userId);
    }
  }

  private SellerMembershipDtos.MemberResponse response(SellerMembershipEntity m) {
    return new SellerMembershipDtos.MemberResponse(
      m.getUser().getId(), m.getUser().getEmail(),
      m.getUser().getProfile() == null ? null : m.getUser().getProfile().getDisplayName(),
      m.getMemberRole(), m.getMembershipStatus(), m.getInvitedByUserId(), m.getCreatedAt());
  }
}
