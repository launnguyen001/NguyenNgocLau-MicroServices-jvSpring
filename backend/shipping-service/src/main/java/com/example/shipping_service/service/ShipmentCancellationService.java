package com.example.shipping_service.service;

import com.example.shipping_service.client.CarrierQuoteClient;
import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.repository.ShipmentRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class ShipmentCancellationService {
  private static final Set<String> CARRIER_PICKED_OR_LATER =
      Set.of("PICKED_UP", "IN_TRANSIT", "DELIVERED", "RETURNED");
  private final ShipmentRepository shipments;
  private final CarrierQuoteClient carrier;
  private final JdbcTemplate jdbc;

  public ShipmentCancellationService(ShipmentRepository shipments, CarrierQuoteClient carrier, JdbcTemplate jdbc) {
    this.shipments = shipments; this.carrier = carrier; this.jdbc = jdbc;
  }

  public boolean cancelForCustomer(UUID orderId, UUID customerId) {
    List<ShipmentEntity> rows = shipments.findByOrderId(orderId);
    for (ShipmentEntity shipment : rows) {
      if (!customerId.equals(shipment.getCustomerId())) return false;
      if (!cancelOne(shipment)) return false;
    }
    recordCancellation(orderId, customerId);
    return true;
  }

  public void cancelFromOrderEvent(UUID orderId) {
    for (ShipmentEntity shipment : shipments.findByOrderId(orderId)) cancelOne(shipment);
    shipments.findByOrderId(orderId).stream().findFirst()
        .ifPresent(shipment -> recordCancellation(orderId, shipment.getCustomerId()));
  }

  public boolean isOrderCancelled(UUID orderId) {
    Integer count = jdbc.queryForObject(
        "SELECT COUNT(*) FROM shipment_order_cancellations WHERE order_id=?", Integer.class, orderId);
    return count != null && count > 0;
  }

  private void recordCancellation(UUID orderId, UUID customerId) {
    if (customerId == null) return;
    jdbc.update("INSERT INTO shipment_order_cancellations(order_id,customer_id,cancelled_at) VALUES (?,?,?) " +
        "ON CONFLICT (order_id) DO NOTHING", orderId, customerId, Instant.now());
  }

  private boolean cancelOne(ShipmentEntity shipment) {
    String status = shipment.getStatus();
    if ("CANCELLED".equals(status)) return true;
    if (CARRIER_PICKED_OR_LATER.contains(status)) return false;

    if ("CREATED".equals(status)) {
      if (shipment.getCarrierOrderCode() == null || shipment.getCarrierOrderCode().isBlank()) return false;
      JsonNode response = carrier.cancelShipment(shipment.getCarrierOrderCode());
      if (response == null || response.path("code").asInt() != 200
          || !response.path("data").isArray() || response.path("data").size() == 0
          || !response.path("data").get(0).path("result").asBoolean(false)) return false;
    }
    shipment.setStatus("CANCELLED");
    shipment.setUpdatedAt(Instant.now());
    shipments.save(shipment);
    return true;
  }
}
