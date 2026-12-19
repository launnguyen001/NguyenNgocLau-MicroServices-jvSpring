package com.example.order_service.saga.service;

import com.example.order_service.entity.MasterOrderEntity;
import com.example.order_service.client.CheckoutClients;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.entity.OrderItemEntity;
import com.example.order_service.event.EventEnvelope;
import com.example.order_service.repository.MasterOrderRepository;
import com.example.order_service.repository.OrderRepository;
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
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckoutSagaResultService {
  private static final String RELEASE_TOPIC = "inventory.release.command.v1";
  private static final String CHECKOUT_READY_TOPIC = "order.checkout.ready.v1";

  private final SagaInstanceRepository sagas;
  private final SagaStepRepository steps;
  private final SagaCompensationLogRepository compensations;
  private final MasterOrderRepository masters;
  private final OrderRepository orders;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final SagaStateTransitionService transitions;
  private final CheckoutClients clients;

  public CheckoutSagaResultService(SagaInstanceRepository sagas, SagaStepRepository steps,
      SagaCompensationLogRepository compensations, MasterOrderRepository masters,
      OrderRepository orders, JdbcTemplate jdbc, ObjectMapper json,
      SagaStateTransitionService transitions, CheckoutClients clients) {
    this.sagas = sagas;
    this.steps = steps;
    this.compensations = compensations;
    this.masters = masters;
    this.orders = orders;
    this.jdbc = jdbc;
    this.json = json;
    this.transitions = transitions;
    this.clients = clients;
  }

  @Transactional
  public void cancelCheckout(UUID masterOrderId, UUID customerId) {
    MasterOrderEntity master = masters.findById(masterOrderId)
        .filter(value -> value.getCustomerId().equals(customerId))
        .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
            org.springframework.http.HttpStatus.NOT_FOUND, "Checkout not found."));
    if ("CANCELLED".equals(master.getStatus()) || "CANCELLATION_PENDING".equals(master.getStatus())) return;
    if (!"PROCESSING".equals(master.getStatus())) {
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.CONFLICT,
          "Checkout can only be cancelled while inventory reservation is processing. After checkout succeeds, cancel seller orders separately.");
    }
    SagaInstanceEntity saga = sagas.findLockedByMasterOrderId(masterOrderId).orElseThrow();
    if (!SagaStatus.RUNNING.name().equals(saga.getStatus())) {
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.CONFLICT, "Checkout Saga is not cancellable in its current state.");
    }
    transitions.transition(saga, SagaStatus.CANCEL_REQUESTED);
    transitions.transition(saga, SagaStatus.COMPENSATING);
    // Keep the public order state unchanged until every successful reservation has been released.
    master.setStatus("CANCELLATION_PENDING");
    masters.save(master);
    for (OrderEntity order : orders.findAllByMasterOrderIdOrderByCreatedAtAsc(masterOrderId)) {
      jdbc.update("INSERT INTO order_status_history(id,order_id,from_status,to_status,actor_type,event_type,note,created_at) VALUES (?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",
          uuidBytes(UUID.randomUUID()), uuidBytes(order.getId()), order.getStatus(), order.getStatus(),
          "CUSTOMER", "CHECKOUT_CANCELLATION_REQUESTED", "Customer requested cancellation while inventory release is pending.");
      Map<String, Object> requestPayload = new LinkedHashMap<>();
      requestPayload.put("orderId", order.getId());
      requestPayload.put("customerId", order.getCustomerId());
      requestPayload.put("targetStatus", "CANCELLED");
      requestPayload.put("actorType", "CUSTOMER");
      requestPayload.put("reasonCode", "CUSTOMER_REQUESTED");
      requestPayload.put("reasonDescription", "Customer cancelled checkout; inventory release is pending.");
      requestPayload.put("items", order.getItems().stream()
          .map(item -> Map.of("sellerId", item.getSellerId())).toList());
      enqueue("order.cancel.requested.v1", order.getId(), requestPayload);
    }
    for (SagaStepEntity step : steps.findBySagaIdOrderByCreatedAtAsc(saga.getId())) {
      if (SagaStepStatus.SUCCEEDED.name().equals(step.getStatus())) {
        OrderEntity order = orders.findLockedById(step.getSellerOrderId()).orElseThrow();
        OrderItemEntity item = order.getItems().stream()
            .filter(value -> value.getSkuId().equals(step.getSkuId())).findFirst().orElseThrow();
        enqueueRelease(saga, step, masterOrderId, order.getId(), item.getSkuId(), step.getReservationId());
      }
    }
    finishCompensationIfPossible(saga, master, saga.getId());
  }

  @Transactional
  public void handleReserveResult(UUID commandId, UUID sagaId, UUID masterOrderId,
      UUID sellerOrderId, UUID skuId, boolean success, UUID reservationId, String failureReason) {
    SagaInstanceEntity saga = sagas.findLockedById(sagaId).orElseThrow();
    SagaStepEntity step = steps.findByCommandId(commandId).orElse(null);
    if (step == null || !SagaStepTypeName.RESERVE.equals(step.getStepType())) return;
    if (!SagaStepStatus.COMMAND_QUEUED.name().equals(step.getStatus())
        && !SagaStepStatus.IN_PROGRESS.name().equals(step.getStatus())) return;

    MasterOrderEntity master = masters.findById(masterOrderId).orElseThrow();
    if (success) {
      step.setStatus(SagaStepStatus.SUCCEEDED.name());
      step.setReservationId(reservationId);
      step.setLastError(null);
      OrderEntity order = orders.findLockedById(sellerOrderId).orElseThrow();
      for (OrderItemEntity item : order.getItems()) {
        if (item.getSkuId().equals(skuId)) item.setReservationId(reservationId);
      }
      orders.saveAndFlush(order);
      steps.saveAndFlush(step);

      if (SagaStatus.RUNNING.name().equals(saga.getStatus())) {
        if (steps.countBySagaIdAndStatus(sagaId, SagaStepStatus.SUCCEEDED.name())
            == steps.countBySagaIdAndStatus(sagaId, SagaStepStatus.COMMAND_QUEUED.name())
                + steps.countBySagaIdAndStatus(sagaId, SagaStepStatus.IN_PROGRESS.name())
                + steps.countBySagaIdAndStatus(sagaId, SagaStepStatus.SUCCEEDED.name())) {
          completeCheckout(saga, master, masterOrderId);
        }
      } else if (SagaStatus.COMPENSATING.name().equals(saga.getStatus())) {
        enqueueRelease(saga, step, masterOrderId, sellerOrderId, skuId, reservationId);
      }
    } else {
      step.setStatus(SagaStepStatus.FAILED.name());
      step.setLastError(safe(failureReason));
      steps.saveAndFlush(step);
      if (SagaStatus.RUNNING.name().equals(saga.getStatus())) {
        transitions.transition(saga, SagaStatus.COMPENSATING);
        master.setStatus("FAILED");
        masters.save(master);
        markSellerOrdersFailed(masterOrderId);
        for (SagaStepEntity completed : steps.findBySagaIdOrderByCreatedAtAsc(sagaId)) {
          if (SagaStepStatus.SUCCEEDED.name().equals(completed.getStatus())) {
            OrderEntity order = orders.findLockedById(completed.getSellerOrderId()).orElseThrow();
            OrderItemEntity item = order.getItems().stream()
                .filter(value -> value.getSkuId().equals(completed.getSkuId())).findFirst().orElseThrow();
            enqueueRelease(saga, completed, masterOrderId, order.getId(), item.getSkuId(), completed.getReservationId());
          }
        }
      }
    }
    steps.saveAndFlush(step);
    finishCompensationIfPossible(saga, master, sagaId);
  }

  @Transactional
  public void requestOrderCancellation(UUID orderId, String targetStatus, String actorType,
      String reasonCode, String reasonDescription) {
    OrderEntity snapshot = orders.findById(orderId).orElseThrow();
    if (snapshot.getMasterOrderId() == null) {
      // Legacy single-order checkout has no Saga rows; perform idempotent Product
      // reservation release synchronously and only then publish the final state.
      OrderEntity legacyOrder = orders.findLockedById(orderId).orElseThrow();
      if (legacyOrder.getCancelRequestedStatus() == null) return;
      for (OrderItemEntity item : legacyOrder.getItems()) {
        if (item.getReservationId() != null) clients.release(item.getReservationId());
      }
      String previous = legacyOrder.getStatus();
      String target = legacyOrder.getCancelRequestedStatus();
      legacyOrder.setStatus(target);
      legacyOrder.setCancelRequestedStatus(null);
      orders.saveAndFlush(legacyOrder);
      addOrderHistory(legacyOrder.getId(), previous, target, legacyOrder.getCancelRequestedActor(),
          "ORDER_CANCELLATION_COMPLETED", legacyOrder.getCancelReasonDescription());
      publishCancellationCompleted(legacyOrder);
      jdbc.update("UPDATE cant_deliver_reasoning SET resolution_status='RESOLVED',resolution_action='INVENTORY_RELEASED',resolved_at=UTC_TIMESTAMP(6),updated_at=UTC_TIMESTAMP(6) WHERE order_id=? AND resolution_status='PENDING'",
          uuidBytes(legacyOrder.getId()));
      return;
    }
    SagaInstanceEntity saga = sagas.findLockedByMasterOrderId(snapshot.getMasterOrderId()).orElseThrow();
    OrderEntity order = orders.findLockedById(orderId).orElseThrow();
    if (order.getCancelRequestedStatus() == null) return;
    if (SagaStatus.COMPLETED.name().equals(saga.getStatus())) {
      transitions.transition(saga, SagaStatus.COMPENSATING);
    } else if (!SagaStatus.COMPENSATING.name().equals(saga.getStatus())) {
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.CONFLICT, "Checkout Saga is not in a cancellable state.");
    }
    for (SagaStepEntity step : steps.findBySagaIdOrderByCreatedAtAsc(saga.getId())) {
      if (!orderId.equals(step.getSellerOrderId())) {
        if (SagaStepStatus.SUCCEEDED.name().equals(step.getStatus())) {
          step.setStatus(SagaStepStatus.COMPENSATED.name());
          steps.save(step);
        }
      } else if (SagaStepStatus.SUCCEEDED.name().equals(step.getStatus())) {
        enqueueRelease(saga, step, order.getMasterOrderId(), orderId, step.getSkuId(), step.getReservationId());
      }
    }
    sagas.save(saga);
    finishCompensationIfPossible(saga, masters.findById(order.getMasterOrderId()).orElseThrow(), saga.getId());
  }

  @Transactional
  public void handleReleaseResult(UUID commandId, UUID sagaId, UUID masterOrderId,
      boolean success, String failureReason) {
    SagaCompensationLogEntity log = compensations.findById(commandId).orElse(null);
    if (log == null || !"COMMAND_QUEUED".equals(log.getStatus())) return;
    SagaStepEntity step = steps.findById(log.getSagaStepId()).orElseThrow();
    SagaInstanceEntity saga = sagas.findLockedById(sagaId).orElseThrow();
    MasterOrderEntity master = masters.findById(masterOrderId).orElseThrow();
    if (success) {
      log.setStatus("COMPENSATED");
      step.setStatus(SagaStepStatus.COMPENSATED.name());
      step.setLastError(null);
    } else {
      log.setStatus("COMPENSATION_FAILED");
      log.setRetryCount(log.getRetryCount() + 1);
      log.setErrorMessage(safe(failureReason));
      step.setStatus(SagaStepStatus.COMPENSATION_FAILED.name());
      step.setLastError(safe(failureReason));
    }
    compensations.save(log);
    steps.save(step);
    finishCompensationIfPossible(saga, master, sagaId);
  }

  private void completeCheckout(SagaInstanceEntity saga, MasterOrderEntity master, UUID masterOrderId) {
    transitions.transition(saga, SagaStatus.COMPLETED);
    master.setStatus("PENDING");
    masters.save(master);
    var sellerOrders = orders.findAllByMasterOrderIdOrderByCreatedAtAsc(masterOrderId);
    for (OrderEntity order : sellerOrders) {
      order.setStatus("PENDING");
      orders.save(order);
      addOrderHistory(order.getId(), "PROCESSING", "PENDING", "SYSTEM",
          "CHECKOUT_RESERVATION_COMPLETED", "All inventory reservations succeeded.");
    }
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("masterOrderId", masterOrderId);
    payload.put("sellerOrderIds", sellerOrders.stream().map(OrderEntity::getId).toList());
    enqueue(CHECKOUT_READY_TOPIC, masterOrderId, payload);
  }

  private void enqueueRelease(SagaInstanceEntity saga, SagaStepEntity step, UUID masterOrderId,
      UUID sellerOrderId, UUID skuId, UUID reservationId) {
    if (reservationId == null) {
      step.setStatus(SagaStepStatus.COMPENSATED.name());
      steps.save(step);
      return;
    }
    UUID commandId = UUID.nameUUIDFromBytes((saga.getId() + ":release:" + step.getId()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    if (compensations.existsById(commandId)) return;
    SagaCompensationLogEntity log = new SagaCompensationLogEntity();
    log.setId(commandId);
    log.setSagaId(saga.getId());
    log.setSagaStepId(step.getId());
    log.setAction("RELEASE_INVENTORY");
    log.setStatus("COMMAND_QUEUED");
    compensations.save(log);

    Map<String, Object> command = new LinkedHashMap<>();
    command.put("commandId", commandId);
    command.put("sagaId", saga.getId());
    command.put("masterOrderId", masterOrderId);
    command.put("sellerOrderId", sellerOrderId);
    command.put("skuId", skuId);
    command.put("reservationId", reservationId);
    enqueue(RELEASE_TOPIC, sellerOrderId, command);
    step.setStatus(SagaStepStatus.COMPENSATION_QUEUED.name());
    steps.save(step);
  }

  private void finishCompensationIfPossible(SagaInstanceEntity saga, MasterOrderEntity master, UUID sagaId) {
    if (!SagaStatus.COMPENSATING.name().equals(saga.getStatus())) return;
    long pending = steps.countBySagaIdAndStatus(sagaId, SagaStepStatus.COMMAND_QUEUED.name())
        + steps.countBySagaIdAndStatus(sagaId, SagaStepStatus.IN_PROGRESS.name())
        + steps.countBySagaIdAndStatus(sagaId, SagaStepStatus.COMPENSATION_QUEUED.name())
        + steps.countBySagaIdAndStatus(sagaId, SagaStepStatus.SUCCEEDED.name());
    if (pending == 0) {
      if (steps.countBySagaIdAndStatus(sagaId, SagaStepStatus.COMPENSATION_FAILED.name()) > 0) {
        transitions.transition(saga, SagaStatus.COMPENSATION_FAILED);
        return;
      }
      OrderEntity requestedOrder = orders.findAllByMasterOrderIdOrderByCreatedAtAsc(master.getId()).stream()
          .filter(value -> value.getCancelRequestedStatus() != null).findFirst().orElse(null);
      if (requestedOrder != null) {
        String previous = requestedOrder.getStatus();
        String target = requestedOrder.getCancelRequestedStatus();
        requestedOrder.setStatus(target);
        requestedOrder.setCancelRequestedStatus(null);
        orders.saveAndFlush(requestedOrder);
        jdbc.update("INSERT INTO order_status_history(id,order_id,from_status,to_status,actor_type,event_type,note,created_at) VALUES (?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",
            uuidBytes(UUID.randomUUID()), uuidBytes(requestedOrder.getId()), previous, target,
            requestedOrder.getCancelRequestedActor(), "ORDER_CANCELLATION_COMPLETED",
            requestedOrder.getCancelReasonDescription());
        jdbc.update("UPDATE cant_deliver_reasoning SET resolution_status='RESOLVED',resolution_action='INVENTORY_RELEASED',resolved_at=UTC_TIMESTAMP(6),updated_at=UTC_TIMESTAMP(6) WHERE order_id=? AND resolution_status='PENDING'",
            uuidBytes(requestedOrder.getId()));
        publishCancellationCompleted(requestedOrder);
        transitions.transition(saga, SagaStatus.CANCELLED);
      } else if ("CANCELLATION_PENDING".equals(master.getStatus())) {
        master.setStatus("CANCELLED");
        masters.save(master);
        for (OrderEntity sellerOrder : orders.findAllByMasterOrderIdOrderByCreatedAtAsc(master.getId())) {
          String previous = sellerOrder.getStatus();
          sellerOrder.setStatus("CANCELLED");
          orders.save(sellerOrder);
          jdbc.update("INSERT INTO order_status_history(id,order_id,from_status,to_status,actor_type,event_type,note,created_at) VALUES (?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",
              uuidBytes(UUID.randomUUID()), uuidBytes(sellerOrder.getId()), previous, "CANCELLED",
              "CUSTOMER", "CHECKOUT_CANCELLATION_COMPLETED", "Customer cancelled checkout; inventory release completed.");
          sellerOrder.setCancelRequestedActor("CUSTOMER");
          sellerOrder.setCancelReasonCode("CUSTOMER_REQUESTED");
          sellerOrder.setCancelReasonDescription("Customer cancelled checkout; inventory release completed.");
          publishCancellationCompleted(sellerOrder);
        }
        transitions.transition(saga, SagaStatus.CANCELLED);
      } else if ("CANCELLED".equals(master.getStatus())) {
        transitions.transition(saga, SagaStatus.CANCELLED);
      } else {
        transitions.transition(saga, SagaStatus.FAILED);
        master.setStatus("FAILED");
        masters.save(master);
      }
    }
  }

  private void publishCancellationCompleted(OrderEntity order) {
    String target = order.getStatus();
    String topic = "CANT_DELIVER".equals(target) ? "order.cant-deliver.v1" : "order.cancelled.v1";
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("orderId", order.getId());
    payload.put("customerId", order.getCustomerId());
    payload.put("status", target);
    payload.put("actorType", order.getCancelRequestedActor());
    payload.put("reasonCode", order.getCancelReasonCode());
    payload.put("reasonDescription", order.getCancelReasonDescription());
    payload.put("items", order.getItems().stream()
        .map(item -> Map.of("sellerId", item.getSellerId())).toList());
    enqueue(topic, order.getId(), payload);
  }

  private void markSellerOrdersFailed(UUID masterOrderId) {
    for (OrderEntity order : orders.findAllByMasterOrderIdOrderByCreatedAtAsc(masterOrderId)) {
      String previous = order.getStatus();
      order.setStatus("FAILED");
      orders.save(order);
      addOrderHistory(order.getId(), previous, "FAILED", "SYSTEM",
          "CHECKOUT_RESERVATION_FAILED", "Inventory reservation failed; checkout compensation started.");
    }
  }

  private void addOrderHistory(UUID orderId, String from, String to, String actor,
      String eventType, String note) {
    jdbc.update("INSERT INTO order_status_history(id,order_id,from_status,to_status,actor_type,event_type,note,created_at) VALUES (?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",
        uuidBytes(UUID.randomUUID()), uuidBytes(orderId), from, to, actor, eventType, note);
  }

  private void enqueue(String topic, UUID aggregateId, Map<String, Object> payload) {
    try {
      EventEnvelope<Map<String, Object>> envelope = EventEnvelope.of(topic, "order-service", "CHECKOUT_SAGA", aggregateId, payload);
      jdbc.update("INSERT INTO order_outbox (aggregate_id,event_type,event_key,payload,created_at) VALUES (?,?,?,?,?)",
          uuidBytes(aggregateId), topic, topic, json.writeValueAsString(envelope), Instant.now());
    } catch (Exception ex) {
      throw new IllegalStateException("Could not persist Saga event " + topic, ex);
    }
  }

  private byte[] uuidBytes(UUID id) {
    return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
  }
  private String safe(String value) { return value == null ? "Inventory command failed." : value.length() > 500 ? value.substring(0, 500) : value; }

  private static final class SagaStepTypeName {
    private static final String RESERVE = "RESERVE_INVENTORY";
  }
}
