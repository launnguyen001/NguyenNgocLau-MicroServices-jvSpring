package com.example.order_service.saga.service;

import com.example.order_service.client.CheckoutClients;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.entity.OrderItemEntity;
import com.example.order_service.event.EventEnvelope;
import com.example.order_service.repository.OrderPersistence;
import com.example.order_service.repository.OrderRepository;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** Coordinates cancellation independently for each seller order in a checkout. */
@Service
public class OrderCancellationSagaService {
  private static final Logger log = LoggerFactory.getLogger(OrderCancellationSagaService.class);
  private static final String RELEASE_TOPIC = "inventory.release.command.v1";
  private static final int MAX_RELEASE_RETRIES = 5;

  private final OrderRepository orders;
  private final OrderPersistence persistence;
  private final CheckoutClients clients;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public OrderCancellationSagaService(OrderRepository orders, OrderPersistence persistence,
      CheckoutClients clients, JdbcTemplate jdbc, ObjectMapper json) {
    this.orders = orders;
    this.persistence = persistence;
    this.clients = clients;
    this.jdbc = jdbc;
    this.json = json;
  }

  @Transactional
  public void requestCancellation(UUID orderId, String actorType) {
    OrderEntity order = orders.findLockedById(orderId).orElse(null);
    if (order == null || order.getCancelRequestedStatus() == null) return;

    var existing = jdbc.query("SELECT status FROM order_cancellation_sagas WHERE order_id=? FOR UPDATE",
        rs -> rs.next() ? rs.getString(1) : null, uuidBytes(orderId));
    if (existing != null) return;

    // PENDING orders do not yet have shipments. Shipping-originated failures have
    // already been persisted by Shipping, so only Order-originated requests call it.
    if (!"SHIPPING".equals(actorType) && !"PENDING".equals(order.getStatus())
        && !clients.cancelShipment(orderId, order.getCustomerId())) {
      persistence.rejectCancellation(order,
          "Shipping refused cancellation because the shipment can no longer be cancelled.");
      return;
    }

    UUID cancellationId = namedId("order-cancellation:" + orderId);
    Instant now = Instant.now();
    jdbc.update("INSERT INTO order_cancellation_sagas(id,order_id,status,retry_count,created_at,updated_at) VALUES (?,?, 'PROCESSING',0,?,?)",
        uuidBytes(cancellationId), uuidBytes(orderId), Timestamp.from(now), Timestamp.from(now));

    int queued = 0;
    for (OrderItemEntity item : order.getItems()) {
      UUID reservationId = item.getReservationId();
      if (reservationId == null) continue;
      UUID stepId = namedId(cancellationId + ":reservation:" + reservationId);
      UUID commandId = namedId(cancellationId + ":release:" + reservationId + ":retry:0");
      String sourceOrder = item.getFlashSaleLineId() == null ? "NORMAL" : "FLASH_SALE";
      jdbc.update("INSERT INTO order_cancellation_saga_steps(id,cancellation_saga_id,command_id,reservation_id,sku_id,source_order,flash_sale_line_id,status,retry_count,created_at,updated_at) VALUES (?,?,?,?,?,?,?,'QUEUED',0,?,?)",
          uuidBytes(stepId), uuidBytes(cancellationId), uuidBytes(commandId), uuidBytes(reservationId),
          uuidBytes(item.getSkuId()), sourceOrder, item.getFlashSaleLineId() == null ? null : uuidBytes(item.getFlashSaleLineId()),
          Timestamp.from(now), Timestamp.from(now));
      enqueueRelease(cancellationId, commandId, order, item.getSkuId(), reservationId,
          sourceOrder, item.getFlashSaleLineId());
      queued++;
    }
    if (queued == 0) completeIfReleased(cancellationId, orderId);
  }

  /** Resumes requests committed by older Order versions or whose Kafka request was not consumed. */
  @Scheduled(fixedDelayString = "${app.order.cancellation-reconcile-delay-ms:30000}")
  @Transactional
  public void resumeUnstartedCancellations() {
    List<Map<String, Object>> pending = jdbc.query("""
        SELECT o.id, o.cancel_requested_actor
        FROM customer_orders o
        LEFT JOIN order_cancellation_sagas c ON c.order_id=o.id
        LEFT JOIN saga_instances checkout_saga ON checkout_saga.master_order_id=o.master_order_id
        WHERE o.cancel_requested_status IS NOT NULL AND c.id IS NULL
          AND (checkout_saga.id IS NULL OR checkout_saga.status<>'MANUAL_REVIEW')
        ORDER BY o.updated_at
        LIMIT 25
        FOR UPDATE
        """, (rs, rowNum) -> Map.of(
            "orderId", rs.getBytes("id"),
            "actorType", rs.getString("cancel_requested_actor") == null
                ? "CUSTOMER" : rs.getString("cancel_requested_actor")));
    for (Map<String, Object> row : pending) {
      UUID orderId = uuid((byte[]) row.get("orderId"));
      try {
        requestCancellation(orderId, String.valueOf(row.get("actorType")));
      } catch (RuntimeException ex) {
        log.warn("Could not resume cancellation Saga for order {}. It will be retried.", orderId, ex);
      }
    }
  }

  public boolean ownsReleaseCommand(UUID commandId) {
    Integer count = jdbc.queryForObject(
        "SELECT COUNT(*) FROM order_cancellation_saga_steps WHERE command_id=?",
        Integer.class, uuidBytes(commandId));
    return count != null && count > 0;
  }

  @Transactional
  public void handleReleaseResult(UUID commandId, boolean success, String failureReason) {
    Map<String, Object> row = jdbc.query("""
        SELECT s.cancellation_saga_id, c.order_id
        FROM order_cancellation_saga_steps s
        JOIN order_cancellation_sagas c ON c.id=s.cancellation_saga_id
        WHERE s.command_id=? AND s.status='QUEUED'
        FOR UPDATE
        """, rs -> rs.next() ? Map.of(
            "sagaId", rs.getBytes("cancellation_saga_id"),
            "orderId", rs.getBytes("order_id")) : null, uuidBytes(commandId));
    if (row == null) return;

    byte[] sagaId = (byte[]) row.get("sagaId");
    byte[] orderId = (byte[]) row.get("orderId");
    jdbc.update("UPDATE order_cancellation_saga_steps SET status=?,last_error=?,updated_at=? WHERE command_id=? AND status='QUEUED'",
        success ? "SUCCEEDED" : "FAILED", success ? null : safe(failureReason),
        Timestamp.from(Instant.now()), uuidBytes(commandId));
    if (success) completeIfReleased(uuid(sagaId), uuid(orderId));
  }

  @Scheduled(fixedDelayString = "${app.order.cancellation-retry-delay-ms:60000}")
  @Transactional
  public void retryFailedReleases() {
    List<byte[]> sagaIds = jdbc.query("SELECT id FROM order_cancellation_sagas WHERE status='PROCESSING' FOR UPDATE",
        (rs, rowNum) -> rs.getBytes(1));
    for (byte[] sagaIdBytes : sagaIds) {
      UUID sagaId = uuid(sagaIdBytes);
      List<Map<String, Object>> failed = jdbc.query("""
          SELECT s.id, s.reservation_id, s.sku_id, s.source_order, s.flash_sale_line_id, s.retry_count,
                 o.id AS order_id, o.master_order_id
          FROM order_cancellation_saga_steps s
          JOIN order_cancellation_sagas c ON c.id=s.cancellation_saga_id
          JOIN customer_orders o ON o.id=c.order_id
          WHERE s.cancellation_saga_id=? AND s.status='FAILED'
          FOR UPDATE
          """, (rs, rowNum) -> {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("stepId", rs.getBytes("id"));
            value.put("reservationId", rs.getBytes("reservation_id"));
            value.put("skuId", rs.getBytes("sku_id"));
            value.put("sourceOrder", rs.getString("source_order"));
            value.put("flashSaleLineId", rs.getBytes("flash_sale_line_id"));
            value.put("retryCount", rs.getInt("retry_count"));
            value.put("orderId", rs.getBytes("order_id"));
            value.put("masterOrderId", rs.getBytes("master_order_id"));
            return value;
          }, sagaIdBytes);

      boolean exhausted = false;
      for (Map<String, Object> step : failed) {
        int retries = (Integer) step.get("retryCount");
        if (retries >= MAX_RELEASE_RETRIES) {
          exhausted = true;
          continue;
        }
        UUID orderId = uuid((byte[]) step.get("orderId"));
        UUID reservationId = uuid((byte[]) step.get("reservationId"));
        UUID commandId = namedId(sagaId + ":release:" + reservationId + ":retry:" + (retries + 1));
        Instant now = Instant.now();
        int changed = jdbc.update("UPDATE order_cancellation_saga_steps SET command_id=?,status='QUEUED',retry_count=retry_count+1,last_error=NULL,updated_at=? WHERE id=? AND status='FAILED'",
            uuidBytes(commandId), Timestamp.from(now), step.get("stepId"));
        if (changed == 0) continue;

        OrderEntity order = orders.findById(orderId).orElseThrow();
        UUID skuId = uuid((byte[]) step.get("skuId"));
        byte[] flashSaleLineBytes = (byte[]) step.get("flashSaleLineId");
        UUID flashSaleLineId = flashSaleLineBytes == null ? null : uuid(flashSaleLineBytes);
        enqueueRelease(sagaId, commandId, order, skuId, reservationId,
            String.valueOf(step.get("sourceOrder")), flashSaleLineId);
      }
      Integer queued = jdbc.queryForObject(
          "SELECT COUNT(*) FROM order_cancellation_saga_steps WHERE cancellation_saga_id=? AND status='QUEUED'",
          Integer.class, sagaIdBytes);
      if (exhausted && (queued == null || queued == 0)) {
        jdbc.update("UPDATE order_cancellation_sagas SET status='FAILED',last_error='Inventory release retry limit exceeded',updated_at=? WHERE id=? AND status='PROCESSING'",
            Timestamp.from(Instant.now()), sagaIdBytes);
      }
    }
  }

  private void completeIfReleased(UUID cancellationId, UUID orderId) {
    Integer pending = jdbc.queryForObject(
        "SELECT COUNT(*) FROM order_cancellation_saga_steps WHERE cancellation_saga_id=? AND status<>'SUCCEEDED'",
        Integer.class, uuidBytes(cancellationId));
    if (pending != null && pending > 0) return;
    OrderEntity order = orders.findLockedById(orderId).orElseThrow();
    if (order.getCancelRequestedStatus() == null) return;
    persistence.completeCancellation(order);
    jdbc.update("UPDATE order_cancellation_sagas SET status='COMPLETED',updated_at=? WHERE id=? AND status='PROCESSING'",
        Timestamp.from(Instant.now()), uuidBytes(cancellationId));
  }

  private void enqueueRelease(UUID cancellationId, UUID commandId, OrderEntity order,
      UUID skuId, UUID reservationId, String sourceOrder, UUID flashSaleLineId) {
    Map<String, Object> command = new LinkedHashMap<>();
    command.put("commandId", commandId);
    command.put("sagaId", cancellationId);
    command.put("masterOrderId", order.getMasterOrderId() == null ? order.getId() : order.getMasterOrderId());
    command.put("sellerOrderId", order.getId());
    command.put("skuId", skuId);
    command.put("reservationId", reservationId);
    command.put("sourceOrder", sourceOrder);
    command.put("flashSaleLineId", flashSaleLineId);
    try {
      EventEnvelope<Map<String, Object>> envelope = EventEnvelope.of(
          RELEASE_TOPIC, "order-service", "ORDER_CANCELLATION_SAGA", order.getId(), command);
      jdbc.update("INSERT INTO order_outbox (aggregate_id,event_type,event_key,payload,created_at) VALUES (?,?,?,?,?)",
          uuidBytes(order.getId()), RELEASE_TOPIC, RELEASE_TOPIC, json.writeValueAsString(envelope), Instant.now());
    } catch (Exception ex) {
      throw new IllegalStateException("Could not persist order cancellation release command.", ex);
    }
  }

  private UUID namedId(String value) {
    return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
  }

  private byte[] uuidBytes(UUID id) {
    return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits())
        .putLong(id.getLeastSignificantBits()).array();
  }

  private UUID uuid(byte[] value) {
    ByteBuffer buffer = ByteBuffer.wrap(value);
    return new UUID(buffer.getLong(), buffer.getLong());
  }

  private String safe(String value) {
    if (value == null || value.isBlank()) return "Product Service rejected the inventory release.";
    return value.length() > 1000 ? value.substring(0, 1000) : value;
  }
}
