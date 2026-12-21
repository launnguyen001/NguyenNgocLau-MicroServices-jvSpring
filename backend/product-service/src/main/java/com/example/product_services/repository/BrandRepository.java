package com.example.product_services.repository;

import com.example.product_services.entity.BrandEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BrandRepository extends JpaRepository<BrandEntity, UUID> {
  boolean existsBySlugIgnoreCase(String slug);
  org.springframework.data.domain.Page<BrandEntity> findByApprovalStatusAndActiveTrue(String approvalStatus, org.springframework.data.domain.Pageable pageable);
}
