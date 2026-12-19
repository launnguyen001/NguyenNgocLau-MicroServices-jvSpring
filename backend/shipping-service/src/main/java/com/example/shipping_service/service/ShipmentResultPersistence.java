package com.example.shipping_service.service;

import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.event.EventEnvelope;
import com.example.shipping_service.repository.ShipmentRepository;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShipmentResultPersistence {
  private final ShipmentRepository shipments;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final String statusTopic;

  public ShipmentResultPersistence(ShipmentRepository shipments, JdbcTemplate jdbc, ObjectMapper json,
      @Value("${app.events.shipment-status-topic:shipment.status.v1}") String statusTopic) {
    this.shipments = shipments; this.jdbc = jdbc; this.json = json; this.statusTopic = statusTopic;
  }

  @Transactional
  public boolean created(UUID shipmentId, String carrierOrderCode) {
    ShipmentEntity shipment = shipments.findById(shipmentId).orElse(null);
    if (shipment == null) return false;
    // Duplicate GHN acknowledgements are successful idempotent replays, not
    // evidence that a concurrent cancellation won the race.
    if ("CANCELLED".equals(shipment.getStatus())) return false;
    if ("CREATED".equals(shipment.getStatus()) || "PICKED_UP".equals(shipment.getStatus())
        || "IN_TRANSIT".equals(shipment.getStatus()) || "RETURNING".equals(shipment.getStatus())
        || "DELIVERED".equals(shipment.getStatus()) || "RETURNED".equals(shipment.getStatus())
        || "CREATE_FAILED".equals(shipment.getStatus())) return true;
    shipment.setCarrierOrderCode(carrierOrderCode);
    shipment.setCreateFailureCode(null);
    shipment.setCreateFailureDescription(null);
    shipment.setStatus("CREATED");
    shipment.setUpdatedAt(Instant.now());
    shipments.save(shipment);
    publish(shipment, "CREATED", null, null, null);
    return true;
  }

  @Transactional
  public void failed(UUID shipmentId, String code, String description, String responsibleParty) {
    ShipmentEntity shipment = shipments.findById(shipmentId).orElse(null);
    if (shipment == null || "CREATED".equals(shipment.getStatus())
        || SetTerminal.isTerminal(shipment.getStatus())) return;
    shipment.setCreateFailureCode(code);
    shipment.setCreateFailureDescription(description);
    shipment.setStatus("CREATE_FAILED");
    shipment.setUpdatedAt(Instant.now());
    shipments.save(shipment);
    publish(shipment, "CREATE_FAILED", code, description, responsibleParty);
  }

  private void publish(ShipmentEntity shipment, String status, String reasonCode,
      String reasonDescription, String responsibleParty) {
    try {
      Map<String, Object> payload = new LinkedHashMap<>();
      payload.put("orderId", shipment.getOrderId());
      payload.put("shipmentId", shipment.getId());
      payload.put("sellerId", shipment.getSellerId());
      if (shipment.getCustomerId() != null) payload.put("customerId", shipment.getCustomerId());
      payload.put("status", status);
      if (reasonCode != null) payload.put("reasonCode", reasonCode);
      if (reasonDescription != null) payload.put("reasonDescription", reasonDescription);
      if (responsibleParty != null) payload.put("responsibleParty", responsibleParty);
      if (shipment.getCarrierOrderCode() != null) payload.put("carrierOrderCode", shipment.getCarrierOrderCode());
      var envelope = EventEnvelope.of(statusTopic, "shipping-service", "SHIPMENT", shipment.getId(), payload);
      jdbc.update("INSERT INTO shipping_outbox(aggregate_id,event_key,payload,created_at) VALUES (?,?,?,?)",
          shipment.getId(), statusTopic, json.writeValueAsString(envelope), Instant.now());
    } catch (Exception ex) {
      throw new IllegalStateException("Could not persist shipment creation result event.", ex);
    }
  }

  private static final class SetTerminal {
    static boolean isTerminal(String status) {
      return "CANCELLED".equals(status) || "CREATE_FAILED".equals(status) || "DELIVERED".equals(status)
          || "RETURNING".equals(status) || "RETURNED".equals(status);
    }
  }
}
