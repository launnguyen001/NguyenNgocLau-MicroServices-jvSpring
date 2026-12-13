package com.example.user_service.mapper;

import com.example.user_service.dto.*;
import com.example.user_service.entity.SellerProfileEntity;
import org.springframework.stereotype.Component;

@Component
public class SellerMapper {

  public SellerResponse toResponse(SellerProfileEntity e) {
    return new SellerResponse(
      e.getId(),
      e.getSlug(),
      e.getDisplayName(),
      e.getLegalName(),
      e.getAccountStatus(),
      e.getVerificationStatus(),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }

  public void apply(SellerProfileEntity e, SellerUpdateRequest r) {
    e.setDisplayName(r.displayName().trim());
    e.setLegalName(r.legalName());
    if (r.accountStatus() != null) e.setAccountStatus(r.accountStatus());
    if (r.verificationStatus() != null) e.setVerificationStatus(
      r.verificationStatus()
    );
  }
}
