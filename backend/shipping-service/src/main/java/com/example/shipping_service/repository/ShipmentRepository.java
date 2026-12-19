package com.example.shipping_service.repository;

import com.example.shipping_service.entity.ShipmentEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface ShipmentRepository extends JpaRepository<ShipmentEntity,UUID>{
  boolean existsByOrderIdAndSellerId(UUID orderId,UUID sellerId);
  Optional<ShipmentEntity> findByOrderIdAndSellerId(UUID orderId,UUID sellerId);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from ShipmentEntity s where s.orderId = :orderId")
  Optional<ShipmentEntity> findLockedByOrderId(@Param("orderId") UUID orderId);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from ShipmentEntity s where s.id = :shipmentId")
  Optional<ShipmentEntity> findLockedByShipmentId(@Param("shipmentId") UUID shipmentId);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from ShipmentEntity s where s.orderId = :orderId and s.sellerId = :sellerId")
  Optional<ShipmentEntity> findLockedByOrderIdAndSellerId(@Param("orderId") UUID orderId, @Param("sellerId") UUID sellerId);
  List<ShipmentEntity> findByOrderId(UUID orderId);
  boolean existsByOrderIdAndStatusIn(UUID orderId, Collection<String> statuses);
  List<ShipmentEntity> findBySellerIdInOrderByCreatedAtDesc(Collection<UUID> sellerIds);
  List<ShipmentEntity> findAllByOrderByCreatedAtDesc();
  List<ShipmentEntity> findTop20ByStatusOrderByCreatedAtAsc(String status);
  List<ShipmentEntity> findTop20ByStatusInOrderByCreatedAtAsc(Collection<String> statuses);
}
