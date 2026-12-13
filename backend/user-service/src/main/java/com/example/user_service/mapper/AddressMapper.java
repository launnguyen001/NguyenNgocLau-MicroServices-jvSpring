package com.example.user_service.mapper;

import com.example.user_service.dto.*;
import com.example.user_service.entity.*;
import org.springframework.stereotype.Component;

@Component
public class AddressMapper {

  public void apply(UserAddressEntity e, AddressRequest r) {
    e.setLabel(r.label());
    e.setRecipientName(r.recipientName());
    e.setRecipientPhoneE164(r.recipientPhoneE164());
    e.setCountryCode(r.countryCode());
    e.setPostalCode(r.postalCode());
    e.setRegion(r.region());
    e.setCity(r.city());
    e.setDistrict(r.district());
    e.setWard(r.ward());
    e.setAddressLine1(r.addressLine1());
    e.setAddressLine2(r.addressLine2());
    e.setDefaultShipping(Boolean.TRUE.equals(r.defaultShipping()));
    e.setDefaultBilling(Boolean.TRUE.equals(r.defaultBilling()));
  }

  public UserAddressResponse toResponse(UserAddressEntity e) {
    return new UserAddressResponse(
      e.getId(),
      e.getUserId(),
      e.getLabel(),
      e.getRecipientName(),
      e.getRecipientPhoneE164(),
      e.getCountryCode(),
      e.getPostalCode(),
      e.getRegion(),
      e.getCity(),
      e.getDistrict(),
      e.getWard(),
      e.getAddressLine1(),
      e.getAddressLine2(),
      Boolean.TRUE.equals(e.getDefaultShipping()),
      Boolean.TRUE.equals(e.getDefaultBilling()),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }

  public void apply(SellerAddressEntity e, SellerAddressRequest r) {
    e.setAddressType(r.addressType());
    e.setContactName(r.contactName());
    e.setContactPhoneE164(r.contactPhoneE164());
    e.setCountryCode(r.countryCode());
    e.setPostalCode(r.postalCode());
    e.setRegion(r.region());
    e.setCity(r.city());
    e.setDistrict(r.district());
    e.setWard(r.ward());
    e.setAddressLine1(r.addressLine1());
    e.setAddressLine2(r.addressLine2());
    e.setLatitude(r.latitude());
    e.setLongitude(r.longitude());
    e.setDefaultAddress(Boolean.TRUE.equals(r.defaultAddress()));
  }

  public SellerAddressResponse toResponse(SellerAddressEntity e) {
    return new SellerAddressResponse(
      e.getId(),
      e.getSellerId(),
      e.getAddressType(),
      e.getContactName(),
      e.getContactPhoneE164(),
      e.getCountryCode(),
      e.getPostalCode(),
      e.getRegion(),
      e.getCity(),
      e.getDistrict(),
      e.getWard(),
      e.getAddressLine1(),
      e.getAddressLine2(),
      e.getLatitude(),
      e.getLongitude(),
      Boolean.TRUE.equals(e.getDefaultAddress()),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }
}
