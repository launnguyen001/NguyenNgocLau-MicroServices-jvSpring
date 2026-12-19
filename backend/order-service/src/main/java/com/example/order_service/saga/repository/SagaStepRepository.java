package com.example.order_service.saga.repository;

import com.example.order_service.saga.entity.SagaStepEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SagaStepRepository extends JpaRepository<SagaStepEntity, UUID> {
  List<SagaStepEntity> findBySagaIdOrderByCreatedAtAsc(UUID sagaId);
  Optional<SagaStepEntity> findByCommandId(UUID commandId);
  long countBySagaIdAndStatus(UUID sagaId, String status);
}
