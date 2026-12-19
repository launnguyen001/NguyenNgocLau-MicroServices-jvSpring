package com.example.order_service.saga.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.order_service.saga.entity.SagaCompensationLogEntity;
import com.example.order_service.saga.entity.SagaInstanceEntity;
import com.example.order_service.saga.entity.SagaStepEntity;
import com.example.order_service.saga.model.SagaStatus;
import com.example.order_service.saga.model.SagaStepStatus;
import com.example.order_service.saga.repository.SagaCompensationLogRepository;
import com.example.order_service.saga.repository.SagaInstanceRepository;
import com.example.order_service.saga.repository.SagaStepRepository;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class CheckoutSagaRecoveryServiceTest {
  @Test
  void failedCompensationIsRequeuedWithNewCommandIdAndSameReservation() throws Exception {
    SagaInstanceRepository sagas = mock(SagaInstanceRepository.class);
    SagaStepRepository steps = mock(SagaStepRepository.class);
    SagaCompensationLogRepository logs = mock(SagaCompensationLogRepository.class);
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    SagaStateTransitionService transitions = new SagaStateTransitionService();

    UUID sagaId = UUID.randomUUID();
    UUID masterId = UUID.randomUUID();
    UUID stepId = UUID.randomUUID();
    UUID sellerOrderId = UUID.randomUUID();
    UUID skuId = UUID.randomUUID();
    UUID reservationId = UUID.randomUUID();

    SagaInstanceEntity saga = new SagaInstanceEntity();
    saga.setId(sagaId);
    saga.setMasterOrderId(masterId);
    saga.setStatus(SagaStatus.COMPENSATION_FAILED.name());

    SagaCompensationLogEntity failed = new SagaCompensationLogEntity();
    failed.setId(UUID.randomUUID());
    failed.setSagaId(sagaId);
    failed.setSagaStepId(stepId);
    failed.setStatus("COMPENSATION_FAILED");
    failed.setRetryCount(1);

    SagaStepEntity step = new SagaStepEntity();
    step.setId(stepId);
    step.setSagaId(sagaId);
    step.setSellerOrderId(sellerOrderId);
    step.setSkuId(skuId);
    step.setReservationId(reservationId);
    step.setStatus(SagaStepStatus.COMPENSATION_FAILED.name());

    when(sagas.findTop20ByStatusOrderByUpdatedAtAsc(SagaStatus.COMPENSATION_FAILED.name()))
        .thenReturn(List.of(saga));
    when(logs.findBySagaIdAndStatusOrderByCreatedAtAsc(sagaId, "COMPENSATION_FAILED"))
        .thenReturn(List.of(failed));
    when(steps.findById(stepId)).thenReturn(Optional.of(step));
    when(logs.existsById(any(UUID.class))).thenReturn(false);
    when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
    ObjectMapper json = mock(ObjectMapper.class);
    when(json.writeValueAsString(any())).thenReturn("{}");

    CheckoutSagaRecoveryService recovery = new CheckoutSagaRecoveryService(
        sagas, steps, logs, transitions, jdbc, json);
    recovery.retryFailedCompensations();

    assertEquals(SagaStatus.COMPENSATING.name(), saga.getStatus());
    assertEquals(SagaStepStatus.COMPENSATION_QUEUED.name(), step.getStatus());
    verify(logs).save(argThat(retry ->
        !retry.getId().equals(failed.getId())
            && retry.getSagaStepId().equals(stepId)
            && retry.getRetryCount() == 1
            && "COMMAND_QUEUED".equals(retry.getStatus())));
    verify(steps).save(step);
    verify(jdbc).update(anyString(), any(Object[].class));
  }
}
