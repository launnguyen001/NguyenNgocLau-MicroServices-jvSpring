package com.example.user_service.service;

import com.example.user_service.dto.*;
import com.example.user_service.entity.*;
import com.example.user_service.enums.AccountStatus;
import com.example.user_service.exception.*;
import com.example.user_service.mapper.UserMapper;
import com.example.user_service.repository.UserRepository;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserService {
  private final UserRepository users;
  private final UserMapper mapper;
  private final SellerMembershipService sellerMemberships;

  public UserService(UserRepository u, UserMapper m, SellerMembershipService sellerMemberships) {
    users = u; mapper = m; this.sellerMemberships = sellerMemberships;
  }

  public UserResponse create(UserCreateRequest r) {
    String email = normalize(r.email());
    if (email == null && (r.phoneE164() == null || r.phoneE164().isBlank()))
      throw new ConflictException("Email or phone is required.");
    if (email != null && users.existsByEmailIgnoreCase(email))
      throw new ConflictException("Email already exists.");
    if (r.phoneE164() != null && users.existsByPhoneE164(r.phoneE164()))
      throw new ConflictException("Phone already exists.");
    UserEntity e = new UserEntity();
    e.setEmail(email);
    e.setPhoneE164(r.phoneE164());
    UserProfileEntity p = new UserProfileEntity();
    p.setUser(e);
    p.setDisplayName(r.displayName().trim());
    e.setProfile(p);
    return mapper.toResponse(users.save(e));
  }

  @Transactional(readOnly = true)
  public UserResponse get(UUID id) { return mapper.toResponse(find(id)); }

  @Transactional(readOnly = true)
  public Page<UserResponse> list(Pageable p) { return users.findAll(p).map(mapper::toResponse); }

  public UserResponse update(UUID id, UserUpdateRequest r) {
    UserEntity e = find(id);
    String email = normalize(r.email());
    if (email != null && users.findByEmailIgnoreCase(email)
        .filter(x -> !x.getId().equals(id)).isPresent())
      throw new ConflictException("Email already exists.");
    if (r.phoneE164() != null && users.existsByPhoneE164(r.phoneE164())
        && !r.phoneE164().equals(e.getPhoneE164()))
      throw new ConflictException("Phone already exists.");
    e.setEmail(email);
    e.setPhoneE164(r.phoneE164());
    if (r.accountStatus() != null) e.setAccountStatus(r.accountStatus());
    UserEntity saved = users.save(e);
    if (saved.getAccountStatus() == AccountStatus.CLOSED) sellerMemberships.suspendAllForUser(id);
    return mapper.toResponse(saved);
  }

  public UserResponse updateContact(UUID id, ContactUpdateRequest r) {
    if (r.email() == null && r.phoneE164() == null)
      throw new ConflictException("At least one contact field must be provided.");
    UserEntity e = find(id);
    if (r.email() != null) {
      String email = normalize(r.email());
      if (users.findByEmailIgnoreCase(email).filter(x -> !x.getId().equals(id)).isPresent())
        throw new ConflictException("Email already exists.");
      e.setEmail(email);
    }
    if (r.phoneE164() != null) {
      if (users.existsByPhoneE164(r.phoneE164()) && !r.phoneE164().equals(e.getPhoneE164()))
        throw new ConflictException("Phone already exists.");
      e.setPhoneE164(r.phoneE164());
    }
    return mapper.toResponse(users.save(e));
  }

  public UserResponse updateProfile(UUID id, UserProfileRequest r) {
    UserEntity e = find(id);
    mapper.applyProfile(e, r);
    return mapper.toResponse(users.save(e));
  }

  public void close(UUID id) {
    UserEntity e = find(id);
    e.setAccountStatus(AccountStatus.CLOSED);
    users.save(e);
    sellerMemberships.suspendAllForUser(id);
  }

  private UserEntity find(UUID id) {
    return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
  }

  private String normalize(String v) {
    return v == null || v.isBlank() ? null : v.trim().toLowerCase();
  }
}
