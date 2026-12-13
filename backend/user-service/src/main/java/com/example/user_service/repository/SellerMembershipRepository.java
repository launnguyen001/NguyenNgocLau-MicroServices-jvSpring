package com.example.user_service.repository;

import com.example.user_service.entity.SellerMembershipEntity;
import com.example.user_service.entity.SellerMembershipId;
import com.example.user_service.enums.MembershipStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SellerMembershipRepository
  extends JpaRepository<SellerMembershipEntity, SellerMembershipId> {
  List<SellerMembershipEntity> findAllByUser_Id(UUID userId);
  List<SellerMembershipEntity> findAllBySellerProfile_Id(UUID sellerId);
  List<SellerMembershipEntity> findAllByUser_IdAndMembershipStatus(UUID userId, MembershipStatus status);

  boolean existsBySellerProfile_IdAndUser_IdAndMembershipStatus(
    UUID sellerId, UUID userId, MembershipStatus status
  );
}
