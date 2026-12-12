package com.example.product_services.repository;

import com.example.product_services.entity.ProductListingEntity;
import java.util.*;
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
    select l from ProductListingEntity l, ProductEntity p
    where l.productId = p.id and l.listingStatus = 'APPROVED'
      and p.approvalStatus = 'APPROVED' and p.active = true
    """)
  Page<ProductListingEntity> findPublicListings(Pageable pageable);
}
