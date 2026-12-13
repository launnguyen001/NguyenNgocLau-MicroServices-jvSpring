package com.example.product_services.repository;

import com.example.product_services.entity.CategoryEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository
  extends JpaRepository<CategoryEntity, UUID> {
  boolean existsBySlugIgnoreCase(String slug);
  org.springframework.data.domain.Page<CategoryEntity> findByApprovalStatusAndActiveTrue(String approvalStatus, org.springframework.data.domain.Pageable pageable);
}
