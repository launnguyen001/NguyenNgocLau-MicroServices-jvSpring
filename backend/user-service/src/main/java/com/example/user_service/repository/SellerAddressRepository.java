package com.example.user_service.repository;

import com.example.user_service.entity.SellerAddressEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SellerAddressRepository
  extends JpaRepository<SellerAddressEntity, UUID> {
  List<SellerAddressEntity> findAllBySellerProfile_Id(UUID sellerId);

  Optional<SellerAddressEntity> findByIdAndSellerProfile_Id(
    UUID id,
    UUID sellerId
  );
}
