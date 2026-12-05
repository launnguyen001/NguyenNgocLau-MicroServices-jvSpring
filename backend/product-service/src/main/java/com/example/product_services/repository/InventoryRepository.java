package com.example.product_services.repository;

import com.example.product_services.entity.InventoryEntity;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface InventoryRepository
  extends JpaRepository<InventoryEntity, UUID> {
  Optional<InventoryEntity> findBySkuId(UUID skuId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select i from InventoryEntity i where i.id=:id")
  Optional<InventoryEntity> findByIdForUpdate(@Param("id") UUID id);
}
