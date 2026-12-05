package com.example.user_service.service;

import com.example.user_service.dto.*;
import com.example.user_service.entity.SellerAddressEntity;
import com.example.user_service.exception.ResourceNotFoundException;
import com.example.user_service.mapper.AddressMapper;
import com.example.user_service.repository.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SellerAddressService {

  private final SellerProfileRepository sellers;
  private final SellerAddressRepository addresses;
  private final AddressMapper mapper;

  public SellerAddressService(
    SellerProfileRepository s,
    SellerAddressRepository a,
    AddressMapper m
  ) {
    sellers = s;
    addresses = a;
    mapper = m;
  }

  public List<SellerAddressResponse> list(UUID sellerId) {
    requireSeller(sellerId);
    return addresses
      .findAllBySellerProfile_Id(sellerId)
      .stream()
      .map(mapper::toResponse)
      .toList();
  }

  public SellerAddressResponse get(UUID sellerId, UUID id) {
    return mapper.toResponse(find(sellerId, id));
  }

  public SellerAddressResponse create(UUID sellerId, SellerAddressRequest r) {
    var seller = requireSeller(sellerId);
    var e = new SellerAddressEntity();
    e.setSellerProfile(seller);
    clearDefault(sellerId, null, r);
    mapper.apply(e, r);
    return mapper.toResponse(addresses.save(e));
  }

  public SellerAddressResponse update(
    UUID sellerId,
    UUID id,
    SellerAddressRequest r
  ) {
    var e = find(sellerId, id);
    clearDefault(sellerId, id, r);
    mapper.apply(e, r);
    return mapper.toResponse(addresses.save(e));
  }

  public void delete(UUID sellerId, UUID id) {
    addresses.delete(find(sellerId, id));
  }

  private void clearDefault(UUID sid, UUID except, SellerAddressRequest r) {
    if (
      Boolean.TRUE.equals(r.defaultAddress())
    ) for (var a : addresses.findAllBySellerProfile_Id(sid)) {
      if (
        (except == null || !a.getId().equals(except)) &&
        a.getAddressType() == r.addressType()
      ) a.setDefaultAddress(false);
    }
  }

  private com.example.user_service.entity.SellerProfileEntity requireSeller(
    UUID id
  ) {
    return sellers
      .findById(id)
      .orElseThrow(() ->
        new ResourceNotFoundException("Seller not found: " + id)
      );
  }

  private SellerAddressEntity find(UUID s, UUID id) {
    return addresses
      .findByIdAndSellerProfile_Id(id, s)
      .orElseThrow(() ->
        new ResourceNotFoundException("Seller address not found: " + id)
      );
  }
}
