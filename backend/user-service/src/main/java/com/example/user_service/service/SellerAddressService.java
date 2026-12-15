package com.example.user_service.service;

import com.example.user_service.dto.*;
import com.example.user_service.entity.SellerAddressEntity;
import com.example.user_service.exception.ResourceNotFoundException;
import com.example.user_service.mapper.AddressMapper;
import com.example.user_service.repository.*;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SellerAddressService {

  private static final Logger log = LoggerFactory.getLogger(SellerAddressService.class);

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

  @Transactional(readOnly = true)
  public List<SellerAddressResponse> list(UUID sellerId) {
    try {
      requireSeller(sellerId);
      return addresses
        .findAllBySellerProfile_Id(sellerId)
        .stream()
        .map(mapper::toResponse)
        .toList();
    } catch (RuntimeException ex) {
      log.error("Could not list addresses for seller {}", sellerId, ex);
      throw ex;
    }
  }

  public SellerAddressResponse get(UUID sellerId, UUID id) {
    return mapper.toResponse(find(sellerId, id));
  }

  public SellerAddressResponse create(UUID sellerId, SellerAddressRequest r) {
    try {
      requireCoordinatePair(r);
      var seller = requireSeller(sellerId);
      var e = new SellerAddressEntity();
      e.setSellerProfile(seller);
      clearDefault(sellerId, null, r);
      // Persist removal of an existing default before inserting the replacement.
      // PostgreSQL enforces ux_seller_addresses_default_by_type immediately.
      addresses.flush();
      mapper.apply(e, r);
      return mapper.toResponse(addresses.saveAndFlush(e));
    } catch (RuntimeException ex) {
      log.error("Could not create an address for seller {}", sellerId, ex);
      throw ex;
    }
  }

  public SellerAddressResponse update(
    UUID sellerId,
    UUID id,
    SellerAddressRequest r
  ) {
    requireCoordinatePair(r);
    var e = find(sellerId, id);
    clearDefault(sellerId, id, r);
    addresses.flush();
    mapper.apply(e, r);
    return mapper.toResponse(addresses.saveAndFlush(e));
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

  private void requireCoordinatePair(SellerAddressRequest request) {
    if ((request.latitude() == null) != (request.longitude() == null)) {
      throw new org.springframework.web.server.ResponseStatusException(
        org.springframework.http.HttpStatus.BAD_REQUEST,
        "Latitude and longitude must be supplied together.");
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
