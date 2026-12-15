package com.example.user_service.service;

import com.example.user_service.dto.*;
import com.example.user_service.entity.UserAddressEntity;
import com.example.user_service.exception.ResourceNotFoundException;
import com.example.user_service.mapper.AddressMapper;
import com.example.user_service.repository.*;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserAddressService {

  private final UserRepository users;
  private final UserAddressRepository addresses;
  private final AddressMapper mapper;

  public UserAddressService(
    UserRepository u,
    UserAddressRepository a,
    AddressMapper m
  ) {
    users = u;
    addresses = a;
    mapper = m;
  }

  public List<UserAddressResponse> list(UUID userId) {
    requireUser(userId);
    return addresses
      .findAllByUser_Id(userId)
      .stream()
      .map(mapper::toResponse)
      .toList();
  }

  public UserAddressResponse get(UUID userId, UUID id) {
    return mapper.toResponse(find(userId, id));
  }

  public UserAddressResponse create(UUID userId, AddressRequest r) {
    var user = requireUser(userId);
    var e = new UserAddressEntity();
    e.setUser(user);
    applyDefaultRules(userId, null, r);
    mapper.apply(e, r);
    return mapper.toResponse(addresses.save(e));
  }

  public UserAddressResponse update(UUID userId, UUID id, AddressRequest r) {
    var e = find(userId, id);
    applyDefaultRules(userId, id, r);
    mapper.apply(e, r);
    return mapper.toResponse(addresses.save(e));
  }

  public void delete(UUID userId, UUID id) {
    addresses.delete(find(userId, id));
  }

  private void applyDefaultRules(UUID userId, UUID except, AddressRequest r) {
    if (
      Boolean.TRUE.equals(r.defaultShipping()) ||
      Boolean.TRUE.equals(r.defaultBilling())
    ) for (var a : addresses.findAllByUser_Id(userId)) {
      if (except == null || !a.getId().equals(except)) {
        if (Boolean.TRUE.equals(r.defaultShipping())) a.setDefaultShipping(
          false
        );
        if (Boolean.TRUE.equals(r.defaultBilling())) a.setDefaultBilling(false);
      }
    }
  }

  private com.example.user_service.entity.UserEntity requireUser(UUID id) {
    return users
      .findById(id)
      .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id)
      );
  }

  private UserAddressEntity find(UUID u, UUID id) {
    return addresses
      .findByIdAndUser_Id(id, u)
      .orElseThrow(() ->
        new ResourceNotFoundException("Address not found: " + id)
      );
  }
}
