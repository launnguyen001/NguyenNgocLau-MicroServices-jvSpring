package com.example.order_service.repository;

import com.example.order_service.entity.OrderEntity;
import com.example.order_service.event.EventEnvelope;
import com.example.order_service.event.OrderEvent;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderPersistence {
  private final OrderRepository orders;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  public OrderPersistence(OrderRepository orders, JdbcTemplate jdbc, ObjectMapper json) {
    this.orders = orders; this.jdbc = jdbc; this.json = json;
  }
  @Transactional
  public OrderEntity saveCreated(OrderEntity order) {
    var saved = orders.saveAndFlush(order);
    addHistory(saved.getId(), null, saved.getStatus(), "SYSTEM", "ORDER_CREATED", null);
    addEvent(saved, "OrderCreated", "order.created.v1");
    return saved;
  }
  @Transactional
  public OrderEntity transition(OrderEntity order, String status, String eventType, String topic) {
    String previousStatus = order.getStatus();
    order.setStatus(status);
    var saved = orders.saveAndFlush(order);
    String actor = eventType.contains("CantDeliver") ? "SELLER_OR_ADMIN" : "SYSTEM";
    addHistory(saved.getId(), previousStatus, status, actor, eventType, null);
    if ("CANT_DELIVER".equals(status)) {
      jdbc.update("INSERT INTO cant_deliver_reasoning(id,order_id,source_service,responsible_party,reason_code,reason_description,resolution_status,created_at,updated_at) VALUES (?,?,?,?,?,?,'PENDING',UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",
          uuidBytes(UUID.randomUUID()), uuidBytes(saved.getId()), "ORDER", actor, "ORDER_CANCELLED_BY_OPERATOR",
          "Seller or administrator cancelled the order before carrier pickup.");
    }
    if ("CANCELLED".equals(status)) resolveDeliveryReasons(order.getId(), "ORDER_CANCELLED");
    addEvent(saved, eventType, topic);
    return saved;
  }
  @Transactional
  public void markShippingStatus(UUID orderId, String shipmentStatus, String reasonCode,
      String reasonDescription, String responsibleParty) {
    String next = switch (shipmentStatus) {
      case "PICKED_UP" -> "PICKUP";
      case "IN_TRANSIT" -> "IN_TRANSIT";
      case "DELIVERED" -> "COMPLETED";
      case "CANT_DELIVER", "CREATE_FAILED" -> "CANT_DELIVER";
      case "RETURNING", "RETURNED" -> "RETURN";
      default -> null;
    };
    if (next == null) return;
    String eligible = switch (next) {
      case "PICKUP" -> "('READY','PICKUP')";
      case "IN_TRANSIT" -> "('PICKUP','IN_TRANSIT')";
      case "COMPLETED" -> "('IN_TRANSIT')";
      case "RETURN" -> "('PICKUP','IN_TRANSIT','RETURN')";
      case "CANT_DELIVER" -> "('CONFIRMED','PACKING','READY','PICKUP','IN_TRANSIT')";
      default -> "()";
    };
    String previousStatus = jdbc.query("SELECT status FROM customer_orders WHERE id=?",
        rs -> rs.next() ? rs.getString(1) : null, uuidBytes(orderId));
    int changed = jdbc.update("UPDATE customer_orders SET status=?,updated_at=UTC_TIMESTAMP(6) WHERE id=? AND status IN " + eligible,
        next, uuidBytes(orderId));
    if (changed > 0) {
      addHistory(orderId, previousStatus, next, "SHIPPING", shipmentStatus, reasonDescription);
      if ("PACKING".equals(next)) resolveDeliveryReasons(orderId, "RETRY_SUCCESS");
      // Keep the JPA first-level cache aligned with the direct JDBC status update.
      OrderEntity saved = orders.findById(orderId).orElseThrow();
      saved.setStatus(next);
      saved = orders.saveAndFlush(saved);
      Map<String, Object> payload = new java.util.LinkedHashMap<>();
      payload.put("orderId", saved.getId());
      payload.put("customerId", saved.getCustomerId());
      payload.put("status", saved.getStatus());
      payload.put("shipmentStatus", shipmentStatus);
      payload.put("responsibleParty", responsibleParty);
      payload.put("reasonCode", reasonCode);
      payload.put("reasonDescription", reasonDescription);
      payload.put("items", saved.getItems().stream().map(item -> Map.of("sellerId", item.getSellerId())).toList());
      String topic = switch (next) {
        case "PICKUP" -> "order.picked-up.v1";
        case "IN_TRANSIT" -> "order.in-transit.v1";
        case "COMPLETED" -> "order.completed.v1";
        case "CANT_DELIVER" -> "order.cant-deliver.v1";
        case "RETURN" -> "order.returned.v1";
        default -> "order.status.changed.v1";
      };
      addEvent(saved, payload, topic);
    }
    if ("RETURNED".equals(shipmentStatus)) resolveDeliveryReasons(orderId, "RETURNED_TO_SELLER");
    if (changed > 0 && "CANT_DELIVER".equals(next)) {
      jdbc.update("INSERT INTO cant_deliver_reasoning(id,order_id,source_service,responsible_party,reason_code,reason_description,resolution_status,resolution_action,resolved_at,created_at,updated_at) " +
          "VALUES (?,?,?,?,?,?, 'RESOLVED','INVENTORY_RELEASED',UTC_TIMESTAMP(6),UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",
        uuidBytes(UUID.randomUUID()), uuidBytes(orderId), "SHIPPING",
        responsibleParty == null || responsibleParty.isBlank() ? "ADMIN" : responsibleParty,
        reasonCode == null || reasonCode.isBlank() ? "ADMIN_CANT_DELIVER" : reasonCode,
        reasonDescription == null || reasonDescription.isBlank() ? "Admin confirmed that this shipment cannot be delivered." : reasonDescription);
    } else if (changed > 0 && "RETURN".equals(next)) {
      jdbc.update("INSERT INTO cant_deliver_reasoning(id,order_id,source_service,responsible_party,reason_code,reason_description,resolution_status,created_at,updated_at) " +
          "VALUES (?,?,?,?,?,?, 'PENDING', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))",
        uuidBytes(UUID.randomUUID()), uuidBytes(orderId), "SHIPPING",
        responsibleParty == null || responsibleParty.isBlank() ? "PLATFORM" : responsibleParty,
        reasonCode == null || reasonCode.isBlank() ? "DELIVERY_RETURN" : reasonCode,
        reasonDescription == null || reasonDescription.isBlank() ? "Shipment entered the return process." : reasonDescription);
    }
  }
  @Transactional
  public void resolveShipmentReturn(UUID orderId) {
    resolveDeliveryReasons(orderId, "RETURNED_TO_SELLER");
  }

  private void resolveDeliveryReasons(UUID orderId, String action) {
    jdbc.update("UPDATE cant_deliver_reasoning SET resolution_status='RESOLVED',resolution_action=?,resolved_at=UTC_TIMESTAMP(6),updated_at=UTC_TIMESTAMP(6) WHERE order_id=? AND resolution_status='PENDING'",
        action, uuidBytes(orderId));
  }
  private void addHistory(UUID orderId, String from, String to, String actor, String event, String note) {
    jdbc.update("INSERT INTO order_status_history(id,order_id,from_status,to_status,actor_type,event_type,note,created_at) VALUES (?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",
        uuidBytes(UUID.randomUUID()), uuidBytes(orderId), from, to, actor, event, note);
  }
  @Transactional
  public OrderEntity requestCancellation(OrderEntity order, String targetStatus, String actorType,
      String reasonCode, String reasonDescription) {
    if (order.getCancelRequestedStatus() != null) return order;
    order.setCancelRequestedStatus(targetStatus);
    order.setCancelRequestedActor(actorType);
    order.setCancelReasonCode(reasonCode);
    order.setCancelReasonDescription(reasonDescription);
    OrderEntity saved = orders.saveAndFlush(order);
    addHistory(saved.getId(), saved.getStatus(), saved.getStatus(), actorType,
        "ORDER_CANCELLATION_REQUESTED", reasonDescription);
    jdbc.update("INSERT INTO cant_deliver_reasoning(id,order_id,source_service,responsible_party,reason_code,reason_description,resolution_status,created_at,updated_at) VALUES (?,?,?,?,?,?,'PENDING',UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",
        uuidBytes(UUID.randomUUID()), uuidBytes(saved.getId()), "ORDER", actorType, reasonCode, reasonDescription);
    try {
      Map<String,Object> payload = new java.util.LinkedHashMap<>();
      payload.put("orderId", saved.getId());
      payload.put("customerId", saved.getCustomerId());
      payload.put("masterOrderId", saved.getMasterOrderId());
      payload.put("targetStatus", targetStatus);
      payload.put("actorType", actorType);
      payload.put("reasonCode", reasonCode);
      payload.put("reasonDescription", reasonDescription);
      payload.put("items", saved.getItems().stream()
          .map(item -> Map.of("sellerId", item.getSellerId())).toList());
      EventEnvelope<Map<String,Object>> envelope = EventEnvelope.of(
          "order.cancel.requested.v1", "order-service", "ORDER", saved.getId(), payload);
      jdbc.update("INSERT INTO order_outbox (aggregate_id,event_type,event_key,payload,created_at) VALUES (?,?,?,?,?)",
          uuidBytes(saved.getId()), "OrderCancellationRequested", "order.cancel.requested.v1",
          json.writeValueAsString(envelope), Instant.now());
    } catch (JacksonException ex) {
      throw new IllegalStateException("Could not serialize order cancellation request.", ex);
    }
    return saved;
  }

  @Transactional
  public void rejectCancellation(OrderEntity order, String note) {
    order.setCancelRequestedStatus(null);
    order.setCancelRequestedActor(null);
    order.setCancelReasonCode(null);
    order.setCancelReasonDescription(null);
    orders.saveAndFlush(order);
    addHistory(order.getId(), order.getStatus(), order.getStatus(), "SYSTEM",
        "ORDER_CANCELLATION_REJECTED", note);
    jdbc.update("UPDATE cant_deliver_reasoning SET resolution_status='RESOLVED',resolution_action='SHIPMENT_CANCELLATION_REFUSED',resolved_at=UTC_TIMESTAMP(6),updated_at=UTC_TIMESTAMP(6) WHERE order_id=? AND resolution_status='PENDING'",
        uuidBytes(order.getId()));
  }

  @Transactional
  public OrderEntity completeCancellation(OrderEntity order) {
    String target = order.getCancelRequestedStatus();
    if (target == null) return order;
    String previous = order.getStatus();
    order.setStatus(target);
    order.setCancelRequestedStatus(null);
    OrderEntity saved = orders.saveAndFlush(order);
    addHistory(saved.getId(), previous, target, saved.getCancelRequestedActor(),
        "ORDER_CANCELLATION_COMPLETED", saved.getCancelReasonDescription());
    jdbc.update("""
        UPDATE seller_confirmation_sagas
        SET status='CANCELLED', updated_at=UTC_TIMESTAMP(6)
        WHERE order_id=? AND status IN ('PROCESSING','COMMITTED_PENDING_CANCELLATION','FAILED')
        """, uuidBytes(saved.getId()));
    jdbc.update("UPDATE cant_deliver_reasoning SET resolution_status='RESOLVED',resolution_action='INVENTORY_RELEASED',resolved_at=UTC_TIMESTAMP(6),updated_at=UTC_TIMESTAMP(6) WHERE order_id=? AND resolution_status='PENDING'",
        uuidBytes(saved.getId()));

    Map<String, Object> payload = new java.util.LinkedHashMap<>();
    payload.put("orderId", saved.getId());
    payload.put("customerId", saved.getCustomerId());
    payload.put("status", target);
    payload.put("actorType", saved.getCancelRequestedActor());
    payload.put("reasonCode", saved.getCancelReasonCode());
    payload.put("reasonDescription", saved.getCancelReasonDescription());
    payload.put("items", saved.getItems().stream()
        .map(item -> Map.of("sellerId", item.getSellerId())).toList());
    String topic = "CANT_DELIVER".equals(target) ? "order.cant-deliver.v1" : "order.cancelled.v1";
    addEvent(saved, payload, topic);
    return saved;
  }

  private void addEvent(OrderEntity order, String eventType, String topic) {
    addEvent(order, OrderEvent.from(order), eventType, topic);
  }
  private void addEvent(OrderEntity order, Object eventPayload, String topic) {
    addEvent(order, eventPayload, topic, topic);
  }
  private void addEvent(OrderEntity order, Object eventPayload, String eventType, String topic) {
    try {
      EventEnvelope<Object> envelope = EventEnvelope.of(
          topic, "order-service", "ORDER", order.getId(), eventPayload);
      String payload = json.writeValueAsString(envelope);
      jdbc.update("INSERT INTO order_outbox (aggregate_id,event_type,event_key,payload,created_at) VALUES (?,?,?,?,?)",
        uuidBytes(order.getId()), eventType, topic, payload, Instant.now());
    } catch (JacksonException ex) { throw new IllegalStateException("Could not serialize order event", ex); }
  }
  private byte[] uuidBytes(UUID id) {
    return java.nio.ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
  }
}
