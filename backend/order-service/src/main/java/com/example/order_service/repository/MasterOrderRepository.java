package com.example.order_service.repository;

import com.example.order_service.entity.MasterOrderEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MasterOrderRepository extends JpaRepository<MasterOrderEntity, UUID> {
  Optional<MasterOrderEntity> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);
}
