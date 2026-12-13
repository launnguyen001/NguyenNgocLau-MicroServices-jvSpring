package com.example.order_service.repository;



import com.example.order_service.entity.OrderEntity;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface OrderRepository extends JpaRepository<OrderEntity, UUID> {
  Optional<OrderEntity> findByIdempotencyKey(String key);
  @EntityGraph(attributePaths = "items") Optional<OrderEntity> findByCustomerIdAndIdempotencyKey(UUID customerId, String key);
  @EntityGraph(attributePaths = "items") Optional<OrderEntity> findByIdAndCustomerId(UUID id, UUID customerId);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @EntityGraph(attributePaths = "items")
  Optional<OrderEntity> findLockedByIdAndCustomerId(UUID id, UUID customerId);
}
