package com.example.product_services.repository;

import com.example.product_services.entity.ProductListingEntity;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductListingRepository
  extends JpaRepository<ProductListingEntity, UUID> {
  boolean existsByProductIdAndSellerId(UUID productId, UUID sellerId);
  List<ProductListingEntity> findBySellerId(UUID sellerId);
}
