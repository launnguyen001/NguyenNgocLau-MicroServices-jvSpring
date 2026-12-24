package com.example.order_service.saga.service;

import com.example.order_service.entity.OrderEntity;
import com.example.order_service.event.EventEnvelope;
import com.example.order_service.repository.OrderPersistence;
import com.example.order_service.repository.OrderRepository;
import tools.jackson.databind.ObjectMapper;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Coordinates asynchronous inventory commit for a seller confirmation.
 * Product commits the complete reservation set for one seller order atomically;
 * Order changes the public status only after the matching result is consumed.
 */
@Service
public class SellerConfirmationSagaService {
  private static final String COMMAND_TOPIC = "inventory.commit.command.v1";

  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final OrderRepository orders;
  private final OrderPersistence persistence;

  public SellerConfirmationSagaService(JdbcTemplate jdbc, ObjectMapper json,
      OrderRepository orders, OrderPersistence persistence) {
    this.jdbc = jdbc;
    this.json = json;
    this.orders = orders;
    this.persistence = persistence;
  }

  @Transactional
  public void requestConfirmation(OrderEntity order, String actorType) {
    if (!"PENDING".equals(order.getStatus()) || order.getCancelRequestedStatus() != null) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Only a pending order without a cancellation request can be confirmed.");
    }
    List<UUID> reservationIds = order.getItems().stream()
        .map(item -> item.getReservationId()).toList();
    if (reservationIds.isEmpty() || reservationIds.stream().anyMatch(id -> id == null)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Every order item must have a completed inventory reservation before confirmation.");
    }

    UUID commandId = UUID.randomUUID();
    Map<String, Object> payload = commandPayload(order, commandId, reservationIds);
    String serialized;
    try {
      serialized = json.writeValueAsString(payload);
    } catch (Exception ex) {
      throw new IllegalStateException("Could not serialize seller confirmation command.", ex);
    }

    Map<String, Object> existing = jdbc.query(
        "SELECT id,status FROM seller_confirmation_sagas WHERE order_id=? FOR UPDATE",
        rs -> rs.next() ? Map.of("id", rs.getBytes("id"), "status", rs.getString("status")) : null,
        uuidBytes(order.getId()));
    if (existing != null) {
      String status = String.valueOf(existing.get("status"));
      if ("PROCESSING".equals(status) || "SUCCEEDED".equals(status)
          || "COMMITTED_PENDING_CANCELLATION".equals(status)) return;
      jdbc.update("""
          UPDATE seller_confirmation_sagas
          SET command_id=?, status='PROCESSING', command_payload=?,
              attempt_count=attempt_count+1, next_retry_at=DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 30 SECOND),
              last_error=NULL, updated_at=UTC_TIMESTAMP(6)
          WHERE order_id=?
          """, uuidBytes(commandId), serialized, uuidBytes(order.getId()));
    } else {
      jdbc.update("""
          INSERT INTO seller_confirmation_sagas
            (id,order_id,command_id,status,attempt_count,command_payload,next_retry_at,created_at,updated_at)
          VALUES (?,?,?,'PROCESSING',1,?,DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 30 SECOND),
                  UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))
          """, uuidBytes(confirmationSagaId(order.getId())), uuidBytes(order.getId()), uuidBytes(commandId), serialized);
    }

    enqueue(order.getId(), payload);
    jdbc.update("""
        INSERT INTO order_status_history
          (id,order_id,from_status,to_status,actor_type,event_type,note,created_at)
        VALUES (?,?,?,?,?,?,?,UTC_TIMESTAMP(6))
        """, uuidBytes(UUID.randomUUID()), uuidBytes(order.getId()), order.getStatus(),
        order.getStatus(), actorType, "SELLER_CONFIRMATION_REQUESTED",
        "Inventory commit is being processed asynchronously.");
  }

  @Transactional
  public void handleCommitResult(UUID commandId, UUID orderId, boolean success, String failureReason) {
    Map<String, Object> saga = jdbc.query(
        "SELECT command_id,status FROM seller_confirmation_sagas WHERE order_id=? FOR UPDATE",
        rs -> rs.next() ? Map.of("commandId", rs.getBytes("command_id"), "status", rs.getString("status")) : null,
        uuidBytes(orderId));
    if (saga == null || !java.util.Arrays.equals((byte[]) saga.get("commandId"), uuidBytes(commandId))
        || !"PROCESSING".equals(saga.get("status"))) return;

    OrderEntity order = orders.findLockedById(orderId).orElse(null);
    if (order == null) {
      jdbc.update("UPDATE seller_confirmation_sagas SET status='MANUAL_REVIEW',last_error=?,updated_at=UTC_TIMESTAMP(6) WHERE order_id=?",
          "Order no longer exists while processing inventory commit.", uuidBytes(orderId));
      return;
    }

    if (!success) {
      String reason = safe(failureReason);
      jdbc.update("UPDATE seller_confirmation_sagas SET status='FAILED',last_error=?,updated_at=UTC_TIMESTAMP(6) WHERE order_id=?",
          reason, uuidBytes(orderId));
      jdbc.update("""
          INSERT INTO order_status_history
            (id,order_id,from_status,to_status,actor_type,event_type,note,created_at)
          VALUES (?,?,?,?,?,?,?,UTC_TIMESTAMP(6))
          """, uuidBytes(UUID.randomUUID()), uuidBytes(orderId), order.getStatus(),
          order.getStatus(), "SYSTEM", "SELLER_CONFIRMATION_FAILED", reason);
      return;
    }

    if (order.getCancelRequestedStatus() != null) {
      jdbc.update("UPDATE seller_confirmation_sagas SET status='COMMITTED_PENDING_CANCELLATION',last_error=NULL,updated_at=UTC_TIMESTAMP(6) WHERE order_id=?",
          uuidBytes(orderId));
      return;
    }

    jdbc.update("UPDATE seller_confirmation_sagas SET status='SUCCEEDED',last_error=NULL,updated_at=UTC_TIMESTAMP(6) WHERE order_id=?",
        uuidBytes(orderId));
    if ("PENDING".equals(order.getStatus())) {
      persistence.transition(order, "CONFIRMED", "OrderConfirmed", "order.confirmed.v1");
    }
  }

  /**
   * Re-enqueues commands whose result has not arrived. The command ID remains
   * stable; Product's reservation states make repeated commits idempotent.
   */
  @Scheduled(fixedDelayString = "${app.saga.confirmation-retry-delay-ms:30000}")
  @Transactional
  public void retryUnansweredConfirmations() {
    List<Map<String, Object>> rows = jdbc.queryForList("""
        SELECT id,order_id,command_payload
        FROM seller_confirmation_sagas
        WHERE status='PROCESSING' AND next_retry_at<=UTC_TIMESTAMP(6)
        ORDER BY next_retry_at
        LIMIT 50
        FOR UPDATE SKIP LOCKED
        """);
    for (Map<String, Object> row : rows) {
      UUID orderId = uuidFromBytes((byte[]) row.get("order_id"));
      String payload = String.valueOf(row.get("command_payload"));
      try {
        @SuppressWarnings("unchecked")
        Map<String, Object> command = json.readValue(payload, Map.class);
        enqueue(orderId, command);
        jdbc.update("""
            UPDATE seller_confirmation_sagas
            SET attempt_count=attempt_count+1,
                next_retry_at=DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 60 SECOND),
                updated_at=UTC_TIMESTAMP(6)
            WHERE id=?
            """, row.get("id"));
      } catch (Exception ex) {
        jdbc.update("""
            UPDATE seller_confirmation_sagas
            SET last_error=?, next_retry_at=DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 60 SECOND),
                updated_at=UTC_TIMESTAMP(6)
            WHERE id=?
            """, safe(ex.getMessage()), row.get("id"));
      }
    }
  }

  private Map<String, Object> commandPayload(OrderEntity order, UUID commandId, List<UUID> reservationIds) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("commandId", commandId);
    payload.put("sagaId", confirmationSagaId(order.getId()));
    payload.put("masterOrderId", order.getMasterOrderId());
    payload.put("sellerOrderId", order.getId());
    payload.put("reservationIds", reservationIds);
    payload.put("sourceOrder", order.getSourceOrder());
    payload.put("reservationSources", order.getItems().stream().map(item -> {
      Map<String, Object> source = new LinkedHashMap<>();
      source.put("reservationId", item.getReservationId());
      source.put("sourceOrder", item.getFlashSaleLineId() == null ? "NORMAL" : "FLASH_SALE");
      source.put("flashSaleLineId", item.getFlashSaleLineId());
      return source;
    }).toList());
    return payload;
  }

  private void enqueue(UUID orderId, Map<String, Object> payload) {
    try {
      EventEnvelope<Map<String, Object>> envelope = EventEnvelope.of(
          COMMAND_TOPIC, "order-service", "ORDER", orderId, payload);
      jdbc.update("""
          INSERT INTO order_outbox (aggregate_id,event_type,event_key,payload,created_at)
          VALUES (?,?,?,?,?)
          """, uuidBytes(orderId), "InventoryCommitCommand", COMMAND_TOPIC,
          json.writeValueAsString(envelope), Instant.now());
    } catch (Exception ex) {
      throw new IllegalStateException("Could not persist seller inventory commit command.", ex);
    }
  }

  private UUID confirmationSagaId(UUID orderId) {
    return UUID.nameUUIDFromBytes(
        (orderId + ":seller-confirmation").getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  private byte[] uuidBytes(UUID id) {
    return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits())
        .putLong(id.getLeastSignificantBits()).array();
  }

  private UUID uuidFromBytes(byte[] value) {
    ByteBuffer buffer = ByteBuffer.wrap(value);
    return new UUID(buffer.getLong(), buffer.getLong());
  }

  private String safe(String value) {
    if (value == null || value.isBlank()) return "Inventory commit failed.";
    return value.length() > 500 ? value.substring(0, 500) : value;
  }
}
