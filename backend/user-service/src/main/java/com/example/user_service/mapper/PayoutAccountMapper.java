package com.example.user_service.mapper;

import com.example.user_service.dto.PayoutAccountResponse;
import com.example.user_service.entity.SellerPayoutAccountEntity;
import org.springframework.stereotype.Component;

@Component
public class PayoutAccountMapper {

  public PayoutAccountResponse toResponse(SellerPayoutAccountEntity e) {
    return new PayoutAccountResponse(
      e.getId(),
      e.getSellerId(),
      e.getProviderCode(),
      e.getAccountHolderName(),
      e.getAccountReferenceLast4(),
      e.getVerificationStatus(),
      e.getVerificationNote(),
      e.getReviewedAt(),
      e.getReviewedBy(),
      Boolean.TRUE.equals(e.getDefaultAccount()),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }
}
