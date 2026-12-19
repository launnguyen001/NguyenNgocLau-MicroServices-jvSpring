package com.example.order_service.saga.repository;

import com.example.order_service.saga.entity.SagaInstanceEntity;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SagaInstanceRepository extends JpaRepository<SagaInstanceEntity, UUID> {
  Optional<SagaInstanceEntity> findByMasterOrderId(UUID masterOrderId);
  List<SagaInstanceEntity> findTop20ByStatusOrderByUpdatedAtAsc(String status);
}
