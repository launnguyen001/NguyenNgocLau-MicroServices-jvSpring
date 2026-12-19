package com.example.order_service.repository;

import com.example.order_service.entity.OrderEntity;
import com.example.order_service.event.EventEnvelope;
import com.example.order_service.event.OrderEvent;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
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
    addEvent(saved, "OrderCreated", "order.created.v1");
    return saved;
  }
  @Transactional
  public OrderEntity transition(OrderEntity order, String status, String eventType, String topic) {
    order.setStatus(status);
    var saved = orders.saveAndFlush(order);
    addEvent(saved, eventType, topic);
    return saved;
  }
  @Transactional
  public void markShippingStatus(UUID orderId, String shipmentStatus) {
    // Transit is not proof of carrier handover. The customer-visible PICKUP
    // state is entered only from GHN's explicit "picked" callback.
    String next = switch (shipmentStatus) {
      case "PICKED_UP" -> "PICKUP";
      case "DELIVERED" -> "COMPLETED";
      case "RETURNED" -> "RETURN";
      default -> null;
    };
    if (next == null) return;
    String eligible = switch (next) {
      case "PICKUP" -> "('READY','PICKUP')";
      case "COMPLETED", "RETURN" -> "('PICKUP')";
      default -> "()";
    };
    jdbc.update("UPDATE customer_orders SET status=?,updated_at=UTC_TIMESTAMP(6) WHERE id=? AND status IN " + eligible,
      next, uuidBytes(orderId));
  }
  private void addEvent(OrderEntity order, String eventType, String topic) {
    try {
      EventEnvelope<OrderEvent> envelope = EventEnvelope.of(
          topic, "order-service", "ORDER", order.getId(), OrderEvent.from(order));
      String payload = json.writeValueAsString(envelope);
      jdbc.update("INSERT INTO order_outbox (aggregate_id,event_type,event_key,payload,created_at) VALUES (?,?,?,?,?)",
        uuidBytes(order.getId()), eventType, topic, payload, Instant.now());
    } catch (JacksonException ex) { throw new IllegalStateException("Could not serialize order event", ex); }
  }
  private byte[] uuidBytes(UUID id) {
    return java.nio.ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
  }
}
