package com.example.order_service.saga.service;

import static org.junit.jupiter.api.Assertions.*;
import com.example.order_service.saga.entity.SagaInstanceEntity;
import com.example.order_service.saga.model.SagaStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SagaStateTransitionServiceTest {
  private final SagaStateTransitionService transitions = new SagaStateTransitionService();

  @Test
  void checkoutCanCompleteOnlyAfterRunning() {
    SagaInstanceEntity saga = saga(SagaStatus.STARTED);
    assertThrows(IllegalStateException.class, () -> transitions.transition(saga, SagaStatus.COMPLETED));
    transitions.transition(saga, SagaStatus.RUNNING);
    transitions.transition(saga, SagaStatus.COMPLETED);
    assertEquals(SagaStatus.COMPLETED.name(), saga.getStatus());
    assertNotNull(saga.getCompletedAt());
  }

  @Test
  void failedCompensationMustRemainRecoverable() {
    SagaInstanceEntity saga = saga(SagaStatus.RUNNING);
    transitions.transition(saga, SagaStatus.COMPENSATING);
    transitions.transition(saga, SagaStatus.COMPENSATION_FAILED);
    assertNull(saga.getCompletedAt());
    transitions.transition(saga, SagaStatus.COMPENSATING);
    assertEquals(SagaStatus.COMPENSATING.name(), saga.getStatus());
  }

  private SagaInstanceEntity saga(SagaStatus status) {
    SagaInstanceEntity saga = new SagaInstanceEntity();
    saga.setId(UUID.randomUUID());
    saga.setMasterOrderId(UUID.randomUUID());
    saga.setStartedAt(Instant.now());
    saga.setStatus(status.name());
    return saga;
  }
}
