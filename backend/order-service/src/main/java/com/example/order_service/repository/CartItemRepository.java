package com.example.order_service.repository;

import com.example.order_service.entity.CartItemEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

public interface CartItemRepository extends JpaRepository<CartItemEntity, UUID> {
  List<CartItemEntity> findByCustomerIdOrderByCreatedAtAsc(UUID customerId);
  Optional<CartItemEntity> findByCustomerIdAndSkuIdAndFlashSaleLineKey(
      UUID customerId, UUID skuId, UUID flashSaleLineKey);
  Optional<CartItemEntity> findByCustomerIdAndId(UUID customerId, UUID id);

  @Transactional
  long deleteByCustomerId(UUID customerId);

  @Transactional
  long deleteByCustomerIdAndSkuId(UUID customerId, UUID skuId);

  @Transactional
  long deleteByCustomerIdAndId(UUID customerId, UUID id);

  @Transactional
  long deleteByCustomerIdAndSkuIdIn(UUID customerId, Collection<UUID> skuIds);
}
