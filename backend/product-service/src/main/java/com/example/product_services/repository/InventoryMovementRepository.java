package com.example.product_services.repository;

import com.example.product_services.entity.InventoryMovementEntity;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryMovementRepository
  extends JpaRepository<InventoryMovementEntity, UUID> {
  List<InventoryMovementEntity> findByInventoryIdOrderByCreatedAtDesc(
    UUID inventoryId
  );
  Optional<InventoryMovementEntity> findByIdempotencyKey(String idempotencyKey);
}
