package com.example.user_service.repository;

import com.example.user_service.entity.SellerProfileEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SellerProfileRepository
  extends JpaRepository<SellerProfileEntity, UUID> {
  Optional<SellerProfileEntity> findBySlug(String slug);

  boolean existsBySlug(String slug);
}
