package com.example.product_services.repository;

import com.example.product_services.entity.InventoryReservationEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface InventoryReservationRepository
  extends JpaRepository<InventoryReservationEntity, UUID> {
  Optional<InventoryReservationEntity> findByIdempotencyKey(
    String idempotencyKey
  );

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from InventoryReservationEntity r where r.id=:id")
  Optional<InventoryReservationEntity> findByIdForUpdate(@Param("id") UUID id);

  List<
    InventoryReservationEntity
  > findTop100ByReservationStatusAndExpiresAtBeforeOrderByExpiresAtAsc(
    String status,
    Instant now
  );
}
