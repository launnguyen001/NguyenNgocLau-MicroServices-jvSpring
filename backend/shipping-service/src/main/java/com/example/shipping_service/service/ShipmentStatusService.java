package com.example.shipping_service.service;

import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.event.EventEnvelope;
import com.example.shipping_service.repository.ShipmentRepository;
import tools.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Admin is the operational actor for delivery milestones; GHN is only a rate provider. */
@Service
public class ShipmentStatusService {
  private final ShipmentRepository shipments;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final String statusTopic;

  public ShipmentStatusService(ShipmentRepository shipments, JdbcTemplate jdbc, ObjectMapper json,
      @Value("${app.events.shipment-status-topic:shipment.status.v1}") String statusTopic) {
    this.shipments = shipments;
    this.jdbc = jdbc;
    this.json = json;
    this.statusTopic = statusTopic;
  }

  @Transactional
  public ShipmentEntity updateByAdmin(UUID shipmentId, String target, String reasonCode,
      String reasonDescription, String note, UUID adminId) {
    ShipmentEntity shipment = shipments.findLockedByShipmentId(shipmentId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shipment not found."));
    String current = shipment.getStatus();
    if (target == null || !java.util.Set.of("PICKED_UP", "IN_TRANSIT", "DELIVERED", "CANT_DELIVER", "RETURN").contains(target)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported shipment status.");
    }
    if (!canTransition(current, target)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Illegal shipment transition: " + current + " -> " + target);
    }
    if (("CANT_DELIVER".equals(target) || "RETURN".equals(target))
        && (blank(reasonCode) || blank(reasonDescription))) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "A reason code and description are required for CANT_DELIVER and RETURN.");
    }

    Instant now = Instant.now();
    shipment.setStatus(target);
    if ("CANT_DELIVER".equals(target) || "RETURN".equals(target)) {
      shipment.setFailureReasonCode(trim(reasonCode, 80));
      shipment.setFailureReasonDescription(trim(reasonDescription, 2000));
    }
    shipment.setUpdatedAt(now);
    shipments.saveAndFlush(shipment);

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("orderId", shipment.getOrderId());
    payload.put("shipmentId", shipment.getId());
    payload.put("sellerId", shipment.getSellerId());
    if (shipment.getCustomerId() != null) payload.put("customerId", shipment.getCustomerId());
    payload.put("status", target);
    payload.put("responsibleParty", "ADMIN");
    payload.put("adminId", adminId);
    if ("CANT_DELIVER".equals(target) || "RETURN".equals(target)) {
      payload.put("reasonCode", trim(reasonCode, 80));
      payload.put("reasonDescription", trim(reasonDescription, 2000));
    }
    if (!blank(note)) payload.put("note", trim(note, 1000));

    try {
      String serialized = json.writeValueAsString(payload);
      jdbc.update("INSERT INTO shipment_tracking_events(id,shipment_id,provider,provider_status,shipment_status,occurred_at,payload) VALUES (?,?,?,?,?,?,?)",
          UUID.randomUUID(), shipment.getId(), "ADMIN", target, target, Timestamp.from(now), serialized);
      var envelope = EventEnvelope.of(statusTopic, "shipping-service", "SHIPMENT", shipment.getId(), payload);
      jdbc.update("INSERT INTO shipping_outbox(aggregate_id,event_key,payload,created_at) VALUES (?,?,?,?)",
          shipment.getId(), statusTopic, json.writeValueAsString(envelope), Timestamp.from(now));
    } catch (Exception ex) {
      throw new IllegalStateException("Could not persist admin shipment status event.", ex);
    }
    return shipment;
  }

  private boolean canTransition(String current, String target) {
    return switch (current) {
      case "AWAITING_SELLER" -> target.equals("CANT_DELIVER");
      case "READY_FOR_HANDOVER" -> target.equals("PICKED_UP") || target.equals("CANT_DELIVER");
      case "PICKED_UP" -> target.equals("IN_TRANSIT") || target.equals("CANT_DELIVER");
      case "IN_TRANSIT" -> target.equals("DELIVERED") || target.equals("CANT_DELIVER") || target.equals("RETURN");
      case "PICKED_UP" -> target.equals("IN_TRANSIT") || target.equals("CANT_DELIVER") || target.equals("RETURN");
      default -> false;
    };
  }

  private boolean blank(String value) { return value == null || value.isBlank(); }
  private String trim(String value, int max) {
    if (value == null) return null;
    String clean = value.trim();
    return clean.length() > max ? clean.substring(0, max) : clean;
  }
}
