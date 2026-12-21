package com.example.order_service.saga.service;

import com.example.order_service.saga.entity.SagaInstanceEntity;
import com.example.order_service.saga.model.SagaStatus;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/** Validates durable Saga lifecycle transitions; persistence remains the caller's transaction boundary. */
@Service
public class SagaStateTransitionService {
  private static final Map<SagaStatus, Set<SagaStatus>> TRANSITIONS = Map.of(
    SagaStatus.STARTED, EnumSet.of(SagaStatus.RUNNING, SagaStatus.CANCEL_REQUESTED, SagaStatus.FAILED),
    SagaStatus.RUNNING, EnumSet.of(SagaStatus.COMPENSATING, SagaStatus.COMPLETED, SagaStatus.CANCEL_REQUESTED, SagaStatus.MANUAL_REVIEW),
    SagaStatus.CANCEL_REQUESTED, EnumSet.of(SagaStatus.COMPENSATING, SagaStatus.COMPLETED, SagaStatus.MANUAL_REVIEW),
    SagaStatus.COMPENSATING, EnumSet.of(SagaStatus.FAILED, SagaStatus.CANCELLED, SagaStatus.COMPENSATION_FAILED, SagaStatus.MANUAL_REVIEW),
    SagaStatus.COMPENSATION_FAILED, EnumSet.of(SagaStatus.COMPENSATING, SagaStatus.MANUAL_REVIEW),
    SagaStatus.MANUAL_REVIEW, EnumSet.of(SagaStatus.COMPENSATING, SagaStatus.FAILED),
    SagaStatus.COMPLETED, EnumSet.of(SagaStatus.COMPENSATING),
    SagaStatus.FAILED, EnumSet.noneOf(SagaStatus.class),
    SagaStatus.CANCELLED, EnumSet.noneOf(SagaStatus.class)
  );

  public void transition(SagaInstanceEntity saga, SagaStatus target) {
    SagaStatus current = SagaStatus.valueOf(saga.getStatus());
    if (current == target) return;
    if (!TRANSITIONS.get(current).contains(target)) {
      throw new IllegalStateException("Illegal Saga transition: " + current + " -> " + target);
    }
    saga.setStatus(target.name());
    if (target == SagaStatus.COMPLETED || target == SagaStatus.FAILED || target == SagaStatus.CANCELLED) {
      saga.setCompletedAt(Instant.now());
    } else {
      saga.setCompletedAt(null);
    }
  }
}
