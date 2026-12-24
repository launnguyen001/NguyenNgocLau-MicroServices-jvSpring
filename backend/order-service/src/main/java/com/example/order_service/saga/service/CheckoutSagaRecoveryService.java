package com.example.order_service.saga.service;

import com.example.order_service.event.EventEnvelope;
import com.example.order_service.saga.entity.SagaCompensationLogEntity;
import com.example.order_service.saga.entity.SagaInstanceEntity;
import com.example.order_service.saga.entity.SagaStepEntity;
import com.example.order_service.saga.model.SagaStatus;
import com.example.order_service.saga.model.SagaStepStatus;
import com.example.order_service.saga.repository.SagaCompensationLogRepository;
import com.example.order_service.saga.repository.SagaInstanceRepository;
import com.example.order_service.saga.repository.SagaStepRepository;
import tools.jackson.databind.ObjectMapper;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Retries failed inventory compensation with a new command identity while
 * preserving the original reservation ID. Product release is idempotent by
 * reservation ID; new command IDs allow Product Inbox to process each retry.
 */
@Service
public class CheckoutSagaRecoveryService {
  private static final Logger log = LoggerFactory.getLogger(CheckoutSagaRecoveryService.class);
  private static final String RELEASE_TOPIC = "inventory.release.command.v1";
  private static final int MAX_COMPENSATION_RETRIES = 5;

  private final SagaInstanceRepository sagas;
  private final SagaStepRepository steps;
  private final SagaCompensationLogRepository compensations;
  private final SagaStateTransitionService transitions;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public CheckoutSagaRecoveryService(SagaInstanceRepository sagas, SagaStepRepository steps,
      SagaCompensationLogRepository compensations, SagaStateTransitionService transitions,
      JdbcTemplate jdbc, ObjectMapper json) {
    this.sagas = sagas; this.steps = steps; this.compensations = compensations;
    this.transitions = transitions; this.jdbc = jdbc; this.json = json;
  }

  @Scheduled(fixedDelayString = "${app.saga.recovery.fixed-delay-ms:60000}")
  @Transactional
  public void retryFailedCompensations() {
    List<SagaInstanceEntity> failedSagas =
        sagas.findTop20ByStatusOrderByUpdatedAtAsc(SagaStatus.COMPENSATION_FAILED.name());
    for (SagaInstanceEntity saga : failedSagas) recover(saga, false);
    for (SagaInstanceEntity saga : sagas.findTop20ByStatusOrderByUpdatedAtAsc(SagaStatus.MANUAL_REVIEW.name())) {
      if ("COMPENSATION_RETRY_EXHAUSTED".equals(saga.getFailureCode())) recover(saga, true);
    }
  }

  private void recover(SagaInstanceEntity saga, boolean retryAfterManualReview) {
    List<SagaCompensationLogEntity> failedLogs =
        compensations.findBySagaIdAndStatusOrderByCreatedAtAsc(saga.getId(), "COMPENSATION_FAILED");
    Map<UUID, SagaCompensationLogEntity> latestByStep = new LinkedHashMap<>();
    for (SagaCompensationLogEntity failed : failedLogs) latestByStep.put(failed.getSagaStepId(), failed);

    if (latestByStep.isEmpty()) {
      transitions.transition(saga, SagaStatus.MANUAL_REVIEW);
      saga.setFailureCode("COMPENSATION_LOG_MISSING");
      saga.setFailureReason("Saga is marked COMPENSATION_FAILED but no failed compensation log exists.");
      sagas.save(saga);
      return;
    }

    for (SagaCompensationLogEntity failed : latestByStep.values()) {
      if (failed.getRetryCount() >= MAX_COMPENSATION_RETRIES && !retryAfterManualReview) {
        transitions.transition(saga, SagaStatus.MANUAL_REVIEW);
        if (failed.getRetryCount() > MAX_COMPENSATION_RETRIES) {
          saga.setFailureCode("COMPENSATION_RECOVERY_RETRY_FAILED");
          saga.setFailureReason("Inventory release still failed after the one-time retry from manual review.");
        } else {
          saga.setFailureCode("COMPENSATION_RETRY_EXHAUSTED");
          saga.setFailureReason("Inventory release exceeded " + MAX_COMPENSATION_RETRIES + " automatic retries.");
        }
        sagas.save(saga);
        log.error("Checkout Saga {} requires manual compensation review.", saga.getId());
        return;
      }
    }

    transitions.transition(saga, SagaStatus.COMPENSATING);
    if (retryAfterManualReview) {
      saga.setFailureCode("COMPENSATION_RECOVERY_ATTEMPTED");
      saga.setFailureReason("Retrying inventory release once after the cause of manual review was corrected.");
    }
    sagas.save(saga);
    for (SagaCompensationLogEntity failed : latestByStep.values()) {
      SagaStepEntity step = steps.findById(failed.getSagaStepId()).orElseThrow();
      if (SagaStepStatus.COMPENSATED.name().equals(step.getStatus())) continue;
      if (step.getReservationId() == null) {
        transitions.transition(saga, SagaStatus.MANUAL_REVIEW);
        saga.setFailureCode("RESERVATION_REFERENCE_MISSING");
        saga.setFailureReason("Cannot retry release because the Saga step has no reservation ID.");
        sagas.save(saga);
        return;
      }
      int attempt = failed.getRetryCount() + 1;
      UUID commandId = UUID.nameUUIDFromBytes((saga.getId() + ":release:" + step.getId() + ":retry:" + attempt)
          .getBytes(StandardCharsets.UTF_8));
      if (compensations.existsById(commandId)) continue;

      SagaCompensationLogEntity retry = new SagaCompensationLogEntity();
      retry.setId(commandId);
      retry.setSagaId(saga.getId());
      retry.setSagaStepId(step.getId());
      retry.setAction("RELEASE_INVENTORY");
      retry.setStatus("COMMAND_QUEUED");
      retry.setRetryCount(failed.getRetryCount());
      compensations.save(retry);

      Map<String, Object> command = new LinkedHashMap<>();
      command.put("commandId", commandId);
      command.put("sagaId", saga.getId());
      command.put("masterOrderId", saga.getMasterOrderId());
      command.put("sellerOrderId", step.getSellerOrderId());
      command.put("skuId", step.getSkuId());
      command.put("reservationId", step.getReservationId());
      command.put("sourceOrder", step.getSourceOrder());
      command.put("flashSaleLineId", step.getFlashSaleLineId());
      enqueue(step.getSellerOrderId(), command);
      step.setStatus(SagaStepStatus.COMPENSATION_QUEUED.name());
      step.setLastError(null);
      steps.save(step);
      log.warn("Requeued inventory release for Saga {} step {} attempt {}.",
          saga.getId(), step.getId(), attempt);
    }
  }

  private void enqueue(UUID aggregateId, Map<String, Object> payload) {
    try {
      EventEnvelope<Map<String, Object>> envelope =
          EventEnvelope.of(RELEASE_TOPIC, "order-service", "CHECKOUT_SAGA", aggregateId, payload);
      jdbc.update("INSERT INTO order_outbox (aggregate_id,event_type,event_key,payload,created_at) VALUES (?,?,?,?,?)",
          uuidBytes(aggregateId), RELEASE_TOPIC, RELEASE_TOPIC, json.writeValueAsString(envelope), Instant.now());
    } catch (Exception ex) {
      throw new IllegalStateException("Could not persist compensation retry command.", ex);
    }
  }

  private byte[] uuidBytes(UUID id) {
    return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
  }
}
