package com.example.order_service.saga.repository;

import com.example.order_service.saga.entity.SagaInstanceEntity;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface SagaInstanceRepository extends JpaRepository<SagaInstanceEntity, UUID> {
  Optional<SagaInstanceEntity> findByMasterOrderId(UUID masterOrderId);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  List<SagaInstanceEntity> findTop20ByStatusOrderByUpdatedAtAsc(String status);
}
