package com.example.product_services.repository;

import com.example.product_services.entity.ProductEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID> {
  boolean existsBySlugIgnoreCase(String slug);
}
