package com.example.product_services.repository;

import com.example.product_services.entity.ProductListingEntity;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductListingRepository
  extends JpaRepository<ProductListingEntity, UUID> {
  boolean existsByProductIdAndSellerId(UUID productId, UUID sellerId);
  List<ProductListingEntity> findBySellerId(UUID sellerId);
  Page<ProductListingEntity> findBySellerIdIn(Collection<UUID> sellerIds, Pageable pageable);

  @Query("""
    select l from ProductListingEntity l, ProductEntity p, BrandEntity b, CategoryEntity c
    where l.productId = p.id and p.brandId = b.id and p.categoryId = c.id
      and l.listingStatus = 'APPROVED'
      and p.approvalStatus = 'APPROVED' and p.active = true
      and b.approvalStatus = 'APPROVED' and b.active = true
      and c.approvalStatus = 'APPROVED' and c.active = true
      and exists (select s.id from SkuEntity s where s.listingId = l.id and s.skuStatus = 'ACTIVE')
    """)
  Page<ProductListingEntity> findPublicListings(Pageable pageable);
}
