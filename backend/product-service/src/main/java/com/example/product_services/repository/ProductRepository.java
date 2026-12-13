package com.example.product_services.repository;

import com.example.product_services.entity.ProductEntity;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID> {
  boolean existsBySlugIgnoreCase(String slug);

  Page<ProductEntity> findBySubmittedBySellerIdIn(java.util.Collection<UUID> sellerIds, Pageable pageable);

  @Query("""
    select p from ProductEntity p
    where p.approvalStatus = 'APPROVED' and p.active = true
    """)
  Page<ProductEntity> findPublicProducts(Pageable pageable);

  @Query("""
    select case when count(p) > 0 then true else false end
    from ProductEntity p
    where p.id = :id and p.approvalStatus = 'APPROVED' and p.active = true
    """)
  boolean isPublicProduct(UUID id);

  boolean existsByIdAndApprovalStatusAndActiveTrue(UUID id, String approvalStatus);
}
