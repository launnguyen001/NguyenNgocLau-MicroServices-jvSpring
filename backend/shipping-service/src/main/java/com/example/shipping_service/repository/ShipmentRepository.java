package com.example.shipping_service.repository;

import com.example.shipping_service.entity.ShipmentEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentRepository extends JpaRepository<ShipmentEntity,UUID>{
  boolean existsByOrderIdAndSellerId(UUID orderId,UUID sellerId);
  Optional<ShipmentEntity> findByOrderIdAndSellerId(UUID orderId,UUID sellerId);
  List<ShipmentEntity> findByOrderId(UUID orderId);
  boolean existsByOrderIdAndStatusIn(UUID orderId, Collection<String> statuses);
  List<ShipmentEntity> findBySellerIdInOrderByCreatedAtDesc(Collection<UUID> sellerIds);
  List<ShipmentEntity> findAllByOrderByCreatedAtDesc();
  List<ShipmentEntity> findTop20ByStatusOrderByCreatedAtAsc(String status);
  List<ShipmentEntity> findTop20ByStatusInOrderByCreatedAtAsc(Collection<String> statuses);
}
