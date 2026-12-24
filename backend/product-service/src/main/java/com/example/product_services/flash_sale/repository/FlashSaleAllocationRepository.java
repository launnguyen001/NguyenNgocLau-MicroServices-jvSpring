package com.example.product_services.flash_sale.repository;

import com.example.product_services.flash_sale.entity.FlashSaleAllocationEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface FlashSaleAllocationRepository
  extends JpaRepository<FlashSaleAllocationEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from FlashSaleAllocationEntity a where a.lineId = :lineId")
  Optional<FlashSaleAllocationEntity> findByLineIdForUpdate(@Param("lineId") UUID lineId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from FlashSaleAllocationEntity a where a.id = :id")
  Optional<FlashSaleAllocationEntity> findByIdForUpdate(@Param("id") UUID id);

  Optional<FlashSaleAllocationEntity> findByLineId(UUID lineId);

  List<FlashSaleAllocationEntity> findByInventoryId(UUID inventoryId);
}
