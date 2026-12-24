package com.example.product_services.flash_sale.repository;

import com.example.product_services.flash_sale.entity.FlashSaleEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface FlashSaleRepository extends JpaRepository<FlashSaleEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select f from FlashSaleEntity f where f.id = :id")
  Optional<FlashSaleEntity> findByIdForUpdate(@Param("id") UUID id);

  List<FlashSaleEntity> findByStatusOrderBySaleStartAtAsc(String status);

  @Query("""
    select f from FlashSaleEntity f
    where f.status <> 'CLOSED' and f.saleEndAt <= :now
    order by f.saleEndAt
    """)
  List<FlashSaleEntity> findDueForClose(@Param("now") Instant now);
}
