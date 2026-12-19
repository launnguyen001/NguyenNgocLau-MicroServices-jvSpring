package com.example.order_service.saga.repository;

import com.example.order_service.saga.entity.SagaInstanceEntity;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface SagaInstanceRepository extends JpaRepository<SagaInstanceEntity, UUID> {
  Optional<SagaInstanceEntity> findByMasterOrderId(UUID masterOrderId);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from SagaInstanceEntity s where s.masterOrderId = :masterOrderId")
  Optional<SagaInstanceEntity> findLockedByMasterOrderId(@Param("masterOrderId") UUID masterOrderId);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from SagaInstanceEntity s where s.id = :sagaId")
  Optional<SagaInstanceEntity> findLockedById(@Param("sagaId") UUID sagaId);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  List<SagaInstanceEntity> findTop20ByStatusOrderByUpdatedAtAsc(String status);
}
