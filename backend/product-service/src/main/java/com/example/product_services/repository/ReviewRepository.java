package com.example.product_services.repository;

import com.example.product_services.entity.ReviewEntity;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<ReviewEntity, UUID> {
  Page<ReviewEntity> findByProductIdAndReviewStatus(
    UUID productId,
    String reviewStatus,
    Pageable pageable
  );
  Page<ReviewEntity> findByReviewStatus(String reviewStatus, Pageable pageable);
}
