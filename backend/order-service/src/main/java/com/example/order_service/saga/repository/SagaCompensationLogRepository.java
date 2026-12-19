package com.example.order_service.saga.repository;

import com.example.order_service.saga.entity.SagaCompensationLogEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SagaCompensationLogRepository extends JpaRepository<SagaCompensationLogEntity, UUID> {
  List<SagaCompensationLogEntity> findBySagaIdOrderByCreatedAtAsc(UUID sagaId);
  List<SagaCompensationLogEntity> findBySagaIdAndStatusOrderByCreatedAtAsc(UUID sagaId, String status);
  long countBySagaIdAndStatus(UUID sagaId, String status);
}
