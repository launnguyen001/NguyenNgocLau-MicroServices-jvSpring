package com.example.product_services.repository;

import com.example.product_services.entity.ProductEntity;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID> {
  boolean existsBySlugIgnoreCase(String slug);
  boolean existsBySlugIgnoreCaseAndIdNot(String slug, UUID id);

  Page<ProductEntity> findBySubmittedBySellerIdIn(java.util.Collection<UUID> sellerIds, Pageable pageable);

  @Query("""
    select p from ProductEntity p, BrandEntity b, CategoryEntity c
    where p.brandId = b.id and p.categoryId = c.id
      and p.approvalStatus = 'APPROVED' and p.active = true
      and b.approvalStatus = 'APPROVED' and b.active = true
      and c.approvalStatus = 'APPROVED' and c.active = true
    """)
  Page<ProductEntity> findPublicProducts(Pageable pageable);

  @Query("""
    select case when count(p) > 0 then true else false end
    from ProductEntity p, BrandEntity b, CategoryEntity c
    where p.id = :id and p.brandId = b.id and p.categoryId = c.id
      and p.approvalStatus = 'APPROVED' and p.active = true
      and b.approvalStatus = 'APPROVED' and b.active = true
      and c.approvalStatus = 'APPROVED' and c.active = true
    """)
  boolean isPublicProduct(UUID id);

  @Query("""
    select p.id from ProductEntity p, BrandEntity b, CategoryEntity c
    where p.id in :ids and p.brandId = b.id and p.categoryId = c.id
      and p.approvalStatus = 'APPROVED' and p.active = true
      and b.approvalStatus = 'APPROVED' and b.active = true
      and c.approvalStatus = 'APPROVED' and c.active = true
    """)
  List<UUID> findPublicProductIdsByIdIn(@Param("ids") Collection<UUID> ids);

  boolean existsByIdAndApprovalStatusAndActiveTrue(UUID id, String approvalStatus);
}
