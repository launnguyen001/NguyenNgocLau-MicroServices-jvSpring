package com.example.product_services.repository;

import com.example.product_services.entity.SkuEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkuRepository extends JpaRepository<SkuEntity, UUID> {
  boolean existsByListingIdAndSkuStatus(UUID listingId, String skuStatus);
  boolean existsByListingIdAndSellerSku(UUID listingId, String sellerSku);
  List<SkuEntity> findByListingId(UUID listingId);
  List<SkuEntity> findByListingIdAndSkuStatus(UUID listingId, String skuStatus);
}
