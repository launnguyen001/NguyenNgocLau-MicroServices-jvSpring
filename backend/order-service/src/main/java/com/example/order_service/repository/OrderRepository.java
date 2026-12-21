package com.example.order_service.repository;
import com.example.order_service.entity.OrderEntity;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface OrderRepository extends JpaRepository<OrderEntity, UUID> {
  Optional<OrderEntity> findByIdempotencyKey(String key);
  @EntityGraph(attributePaths = "items")
  List<OrderEntity> findAllByMasterOrderIdOrderByCreatedAtAsc(UUID masterOrderId);
  @EntityGraph(attributePaths = "items") Optional<OrderEntity> findByCustomerIdAndIdempotencyKey(UUID customerId, String key);
  @EntityGraph(attributePaths = "items") Optional<OrderEntity> findByIdAndCustomerId(UUID id, UUID customerId);
  @Override
  @EntityGraph(attributePaths = "items") Optional<OrderEntity> findById(UUID id);
  boolean existsByIdAndCustomerId(UUID id, UUID customerId);
  @EntityGraph(attributePaths = "items")
  org.springframework.data.domain.Page<OrderEntity> findByCustomerIdOrderByCreatedAtDesc(UUID customerId, org.springframework.data.domain.Pageable pageable);
  @EntityGraph(attributePaths = "items")
  org.springframework.data.domain.Page<OrderEntity> findDistinctByItemsSellerIdIn(java.util.Collection<UUID> sellerIds, org.springframework.data.domain.Pageable pageable);
  @Override
  @EntityGraph(attributePaths = "items")
  org.springframework.data.domain.Page<OrderEntity> findAll(org.springframework.data.domain.Pageable pageable);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @EntityGraph(attributePaths = "items")
  Optional<OrderEntity> findLockedById(UUID id);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @EntityGraph(attributePaths = "items")
  Optional<OrderEntity> findLockedByIdAndCustomerId(UUID id, UUID customerId);
}
