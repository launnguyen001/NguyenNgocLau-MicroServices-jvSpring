package com.example.order_service.repository;

import com.example.order_service.entity.CantDeliverReasoningEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CantDeliverReasoningRepository extends JpaRepository<CantDeliverReasoningEntity, UUID> {
  List<CantDeliverReasoningEntity> findByOrderIdOrderByCreatedAtDesc(UUID orderId);
}
