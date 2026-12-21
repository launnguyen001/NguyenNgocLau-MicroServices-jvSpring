package com.example.user_service.service;

import com.example.user_service.event.outbox.UserDomainEventOutbox;

import com.example.user_service.dto.*;
import com.example.user_service.entity.*;
import com.example.user_service.enums.*;
import com.example.user_service.exception.*;
import com.example.user_service.mapper.SellerMapper;
import com.example.user_service.repository.*;
import java.util.UUID;
import java.util.Map;
import org.springframework.data.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SellerService {
  private final SellerProfileRepository sellers;
  private final UserRepository users;
  private final SellerMembershipRepository memberships;
  private final SellerMapper mapper;
  private final JdbcTemplate jdbc;
  private final UserDomainEventOutbox eventOutbox;

  public SellerService(SellerProfileRepository s, UserRepository u,
      SellerMembershipRepository m, SellerMapper x, JdbcTemplate jdbc, UserDomainEventOutbox eventOutbox) {
    sellers = s;
    users = u;
    memberships = m;
    mapper = x;
    this.jdbc = jdbc;
    this.eventOutbox = eventOutbox;
  }

  public SellerResponse create(SellerCreateRequest r) {
    String slug = r.slug().trim().toLowerCase();
    if (sellers.existsBySlug(slug)) throw new ConflictException("Seller slug already exists.");
    UserEntity owner = users.findById(r.ownerUserId())
      .orElseThrow(() -> new ResourceNotFoundException("Owner user not found."));
    if (owner.getAccountStatus() != AccountStatus.ACTIVE)
      throw new ConflictException("Owner user must be ACTIVE.");

    SellerProfileEntity e = new SellerProfileEntity();
    e.setSlug(slug);
    e.setDisplayName(r.displayName().trim());
    e.setLegalName(r.legalName());
    e = sellers.save(e);

    SellerMembershipEntity m = new SellerMembershipEntity();
    m.setId(new SellerMembershipId(e.getId(), owner.getId()));
    m.setSellerProfile(e);
    m.setUser(owner);
    m.setMemberRole(MembershipRole.OWNER);
    m.setMembershipStatus(MembershipStatus.ACTIVE);
    memberships.save(m);

    // Flush the owner first because the following role assignment uses JDBC and must see the user row.
    users.flush();
    // SELLER is a capability role; concrete seller access remains scoped by membership.
    jdbc.update("""
      INSERT INTO user_roles (user_id, role_id)
      SELECT ?, id FROM roles WHERE role_code = 'SELLER'
      ON CONFLICT (user_id, role_id) DO NOTHING
      """, owner.getId());
    eventOutbox.enqueue("seller.created.v1", "SELLER", e.getId(),
      Map.of("sellerId", e.getId(), "displayName", e.getDisplayName(), "ownerUserId", owner.getId()),
      Map.of("type", "USER", "userId", owner.getId()));
    return mapper.toResponse(e);
  }

  @Transactional(readOnly = true)
  public SellerResponse get(UUID id) { return mapper.toResponse(find(id)); }

  @Transactional(readOnly = true)
  public SellerContactResponse getContact(UUID id) {
    SellerProfileEntity seller = find(id);
    if (seller.getAccountStatus() != SellerAccountStatus.ACTIVE) {
      throw new ResourceNotFoundException("Shop is not available for contact.");
    }
    SellerMembershipEntity owner = memberships
      .findFirstBySellerProfile_IdAndMemberRoleAndMembershipStatus(
        id, MembershipRole.OWNER, MembershipStatus.ACTIVE
      )
      .filter(member -> member.getUser().getAccountStatus() == AccountStatus.ACTIVE)
      .orElseThrow(() -> new ResourceNotFoundException("Shop contact is unavailable."));
    return new SellerContactResponse(owner.getUser().getId());
  }

  @Transactional(readOnly = true)
  public Page<SellerResponse> list(Pageable p) { return sellers.findAll(p).map(mapper::toResponse); }

  public SellerResponse update(UUID id, SellerUpdateRequest r) {
    var e = find(id);
    SellerVerificationStatus oldVerification = e.getVerificationStatus();
    SellerAccountStatus oldAccountStatus = e.getAccountStatus();
    mapper.apply(e, r);
    SellerProfileEntity saved = sellers.save(e);
    syncSellerCapabilities(id);
    if (oldVerification != saved.getVerificationStatus()) {
      String eventType = switch (saved.getVerificationStatus()) {
        case VERIFIED -> "seller.verification.approved.v1";
        case REJECTED -> "seller.verification.rejected.v1";
        case PENDING_REVIEW -> "seller.verification.submitted.v1";
        default -> null;
      };
      if (eventType != null) eventOutbox.enqueue(eventType, "SELLER", id,
        Map.of("sellerId", id, "displayName", saved.getDisplayName(),
          "verificationStatus", saved.getVerificationStatus().name()),
        Map.of("type", "SELLER_MEMBERS", "sellerId", id));
    }
    if (oldAccountStatus != saved.getAccountStatus()) {
      String eventType = switch (saved.getAccountStatus()) {
        case SUSPENDED -> "seller.suspended.v1";
        case ACTIVE -> "seller.reactivated.v1";
        case CLOSED -> "seller.closed.v1";
        default -> null;
      };
      if (eventType != null) eventOutbox.enqueue(eventType, "SELLER", id,
        Map.of("sellerId", id, "displayName", saved.getDisplayName(),
          "accountStatus", saved.getAccountStatus().name()),
        Map.of("type", "SELLER_MEMBERS", "sellerId", id));
    }
    return mapper.toResponse(saved);
  }

  public void close(UUID id) {
    var e = find(id);
    if (e.getAccountStatus() == SellerAccountStatus.CLOSED) return;
    e.setAccountStatus(SellerAccountStatus.CLOSED);
    SellerProfileEntity saved = sellers.save(e);
    syncSellerCapabilities(id);
    eventOutbox.enqueue("seller.closed.v1", "SELLER", id,
      Map.of("sellerId", id, "displayName", saved.getDisplayName()),
      Map.of("type", "SELLER_MEMBERS", "sellerId", id));
  }

  private void syncSellerCapabilities(UUID sellerId) {
    for (SellerMembershipEntity membership : memberships.findAllBySellerProfile_Id(sellerId)) {
      UUID userId = membership.getUser().getId();
      boolean active = users.findById(userId)
        .filter(user -> user.getAccountStatus() == AccountStatus.ACTIVE).isPresent()
        && memberships.findAllByUser_Id(userId).stream()
          .anyMatch(m -> m.getMembershipStatus() == MembershipStatus.ACTIVE
            && m.getSellerProfile().getAccountStatus() != SellerAccountStatus.SUSPENDED
            && m.getSellerProfile().getAccountStatus() != SellerAccountStatus.CLOSED);
      if (active) jdbc.update("""
        INSERT INTO user_roles (user_id, role_id)
        SELECT ?, id FROM roles WHERE role_code = 'SELLER'
        ON CONFLICT (user_id, role_id) DO NOTHING
        """, userId);
      else jdbc.update("""
        DELETE FROM user_roles WHERE user_id = ?
          AND role_id = (SELECT id FROM roles WHERE role_code = 'SELLER')
        """, userId);
    }
  }

  private SellerProfileEntity find(UUID id) {
    return sellers.findById(id).orElseThrow(() -> new ResourceNotFoundException("Seller not found: " + id));
  }
}
