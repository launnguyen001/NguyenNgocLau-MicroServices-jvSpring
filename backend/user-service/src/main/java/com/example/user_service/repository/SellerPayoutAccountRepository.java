package com.example.user_service.repository;

import com.example.user_service.entity.SellerPayoutAccountEntity;
import com.example.user_service.enums.PayoutVerificationStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SellerPayoutAccountRepository
  extends JpaRepository<SellerPayoutAccountEntity, UUID> {
  List<SellerPayoutAccountEntity> findAllBySellerProfile_Id(UUID sellerId);

  Optional<SellerPayoutAccountEntity> findByIdAndSellerProfile_Id(
    UUID id,
    UUID sellerId
  );

  List<SellerPayoutAccountEntity> findAllByVerificationStatusOrderByCreatedAtAsc(
    PayoutVerificationStatus status
  );
}
