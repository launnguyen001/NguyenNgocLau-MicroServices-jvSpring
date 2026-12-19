package com.example.shipping_service.service;

import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.repository.ShipmentRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

@Service
public class ShipmentCancellationService {
  private static final Set<String> PICKED_OR_TERMINAL =
      Set.of("PICKED_UP", "IN_TRANSIT", "DELIVERED", "CANT_DELIVER");
  private final ShipmentRepository shipments;
  private final JdbcTemplate jdbc;

  public ShipmentCancellationService(ShipmentRepository shipments, JdbcTemplate jdbc) {
    this.shipments = shipments;
    this.jdbc = jdbc;
  }

  @Transactional
  public boolean cancelForCustomer(UUID orderId, UUID customerId) {
    lockOrderLifecycle(orderId);
    ShipmentEntity shipment = shipments.findLockedByOrderId(orderId).orElse(null);
    if (shipment != null && (!customerId.equals(shipment.getCustomerId()) || !cancelOne(shipment))) return false;
    recordCancellation(orderId, customerId);
    return true;
  }

  @Transactional
  public void cancelFromOrderEvent(UUID orderId, UUID customerId) {
    lockOrderLifecycle(orderId);
    ShipmentEntity shipment = shipments.findLockedByOrderId(orderId).orElse(null);
    if (shipment != null) cancelOne(shipment);
    recordCancellation(orderId, customerId);
  }

  /** Shares a transaction-scoped lock with cancellation so a shipment cannot be created concurrently after a cancel marker. */
  public void lockOrderForShipmentCreation(UUID orderId) {
    lockOrderLifecycle(orderId);
  }

  private void lockOrderLifecycle(UUID orderId) {
    jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtext(?))", Object.class, orderId.toString());
  }

  public boolean isOrderCancelled(UUID orderId) {
    Boolean cancelled = jdbc.queryForObject(
        "SELECT EXISTS (SELECT 1 FROM shipment_order_cancellations WHERE order_id=?)", Boolean.class, orderId);
    return Boolean.TRUE.equals(cancelled);
  }

  private void recordCancellation(UUID orderId, UUID customerId) {
    if (customerId == null) return;
    jdbc.update("INSERT INTO shipment_order_cancellations(order_id,customer_id,cancelled_at) VALUES (?,?,?) " +
        "ON CONFLICT (order_id) DO NOTHING", orderId, customerId, Timestamp.from(Instant.now()));
  }

  private boolean cancelOne(ShipmentEntity shipment) {
    String status = shipment.getStatus();
    if ("CANCELLED".equals(status)) return true;
    if (PICKED_OR_TERMINAL.contains(status)) return false;
    shipment.setStatus("CANCELLED");
    shipment.setUpdatedAt(Instant.now());
    shipments.save(shipment);
    return true;
  }
}
