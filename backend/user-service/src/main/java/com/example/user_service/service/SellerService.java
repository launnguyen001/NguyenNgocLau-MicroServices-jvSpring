package com.example.user_service.service;

import com.example.user_service.dto.*;
import com.example.user_service.entity.*;
import com.example.user_service.enums.*;
import com.example.user_service.exception.*;
import com.example.user_service.mapper.SellerMapper;
import com.example.user_service.repository.*;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SellerService {

  private final SellerProfileRepository sellers;
  private final UserRepository users;
  private final SellerMembershipRepository memberships;
  private final SellerMapper mapper;

  public SellerService(
    SellerProfileRepository s,
    UserRepository u,
    SellerMembershipRepository m,
    SellerMapper x
  ) {
    sellers = s;
    users = u;
    memberships = m;
    mapper = x;
  }

  public SellerResponse create(SellerCreateRequest r) {
    String slug = r.slug().trim().toLowerCase();
    if (sellers.existsBySlug(slug)) throw new ConflictException(
      "Seller slug already exists."
    );
    UserEntity owner = users
      .findById(r.ownerUserId())
      .orElseThrow(() -> new ResourceNotFoundException("Owner user not found.")
      );
    if (
      owner.getAccountStatus() != AccountStatus.ACTIVE
    ) throw new ConflictException("Owner user must be ACTIVE.");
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
    return mapper.toResponse(e);
  }

  @Transactional(readOnly = true)
  public SellerResponse get(UUID id) {
    return mapper.toResponse(find(id));
  }

  @Transactional(readOnly = true)
  public Page<SellerResponse> list(Pageable p) {
    return sellers.findAll(p).map(mapper::toResponse);
  }

  public SellerResponse update(UUID id, SellerUpdateRequest r) {
    var e = find(id);
    mapper.apply(e, r);
    return mapper.toResponse(sellers.save(e));
  }

  public void close(UUID id) {
    var e = find(id);
    e.setAccountStatus(SellerAccountStatus.CLOSED);
    sellers.save(e);
  }

  private SellerProfileEntity find(UUID id) {
    return sellers
      .findById(id)
      .orElseThrow(() ->
        new ResourceNotFoundException("Seller not found: " + id)
      );
  }
}
