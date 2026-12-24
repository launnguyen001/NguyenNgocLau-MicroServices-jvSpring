package com.example.product_services.flash_sale.repository;

import com.example.product_services.flash_sale.entity.FlashSaleLineEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface FlashSaleLineRepository extends JpaRepository<FlashSaleLineEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select l from FlashSaleLineEntity l where l.id = :id")
  Optional<FlashSaleLineEntity> findByIdForUpdate(@Param("id") UUID id);

  List<FlashSaleLineEntity> findByFlashSaleId(UUID flashSaleId);

  List<FlashSaleLineEntity> findBySellerIdOrderByCreatedAtDesc(UUID sellerId);

  Optional<FlashSaleLineEntity> findByFlashSaleIdAndSellerIdAndSkuId(
    UUID flashSaleId, UUID sellerId, UUID skuId);
}
