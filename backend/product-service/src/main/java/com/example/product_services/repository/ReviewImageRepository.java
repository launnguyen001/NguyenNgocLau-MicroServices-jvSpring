package com.example.product_services.repository;

import com.example.product_services.entity.ReviewImageEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewImageRepository
  extends JpaRepository<ReviewImageEntity, UUID> {
  List<ReviewImageEntity> findByReviewIdOrderByDisplayOrderAsc(UUID reviewId);
}
