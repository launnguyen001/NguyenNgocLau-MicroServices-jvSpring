package com.example.shipping_service.service;

import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.event.EventEnvelope;
import com.example.shipping_service.repository.ShipmentRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CarrierStatusService {
  private final ShipmentRepository shipments;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final String statusTopic;

  public CarrierStatusService(ShipmentRepository shipments, JdbcTemplate jdbc, ObjectMapper json,
      @Value("${app.events.shipment-status-topic:shipment.status.v1}") String statusTopic) {
    this.shipments = shipments; this.jdbc = jdbc; this.json = json; this.statusTopic = statusTopic;
  }

  @Transactional
  public void ghn(UUID shipmentId, String carrierStatus, JsonNode payload) {
    String value = carrierStatus == null ? "" : carrierStatus.toLowerCase(Locale.ROOT);
    if ("picked".equals(value)) apply(shipmentId, carrierStatus, "PICKED_UP", null, null, payload);
    else if (Set.of("storing", "sorting", "transporting", "delivering", "money_collect_delivering").contains(value))
      apply(shipmentId, carrierStatus, "IN_TRANSIT", null, null, payload);
    else if ("delivered".equals(value)) apply(shipmentId, carrierStatus, "DELIVERED", null, null, payload);
    else if (Set.of("delivery_fail", "waiting_to_return", "return", "return_transporting",
        "return_sorting", "returning", "return_fail", "lost", "damage", "scrap").contains(value))
      apply(shipmentId, carrierStatus, "RETURNING", reasonCode(value, payload), reasonDescription(value, payload), payload);
    else if ("returned".equals(value))
      apply(shipmentId, carrierStatus, "RETURNED", reasonCode(value, payload), reasonDescription(value, payload), payload);
    else if (Set.of("cancel", "exception").contains(value)) {
      String failureState = afterPickup(shipmentId) ? "RETURNING" : "CREATE_FAILED";
      apply(shipmentId, carrierStatus, failureState, reasonCode(value, payload), reasonDescription(value, payload), payload);
    }
  }

  private boolean afterPickup(UUID shipmentId) {
    String status = shipments.findById(shipmentId).map(ShipmentEntity::getStatus).orElse("");
    return Set.of("PICKED_UP", "IN_TRANSIT", "RETURNING").contains(status);
  }

  private String reasonCode(String status, JsonNode payload) {
    String code = payload == null ? null : payload.path("ReasonCode").asString(null);
    return code == null || code.isBlank() ? "GHN_" + status.toUpperCase(Locale.ROOT) : code;
  }

  private String reasonDescription(String status, JsonNode payload) {
    String reason = payload == null ? null : payload.path("Reason").asString(null);
    return reason == null || reason.isBlank() ? "GHN reported shipment status: " + status : reason;
  }

  private void apply(UUID shipmentId, String providerStatus, String next, String reasonCode,
      String reasonDescription, JsonNode payload) {
    ShipmentEntity shipment = shipments.findById(shipmentId).orElse(null);
    if (shipment == null || !"GHN".equals(shipment.getProvider())) return;
    String current = shipment.getStatus();
    Instant now = Instant.now();
    if (!recordTracking(shipment, providerStatus, next, now, payload)) return;
    if (Set.of("CANCELLED", "DELIVERED", "RETURNED", "CREATE_FAILED").contains(current) || next.equals(current)) return;

    // A webhook may overtake the synchronous create response. Emit missing
    // milestones first so Order sees CONFIRMED -> PACKING -> PICKUP/RETURN.
    if (Set.of("CREATE_PENDING", "READY_FOR_CARRIER").contains(current)
        && !"CANCELLED".equals(next)) {
      publishStatus(shipment, "CREATED", null, null, null, now);
    }
    if (Set.of("RETURNING", "RETURNED", "DELIVERED").contains(next) && !"PICKED_UP".equals(current)) {
      publishStatus(shipment, "PICKED_UP", null, null, null, now);
    }

    // An out-of-order "picked" callback after "transporting" must still be
    // relayed to Order as a pickup milestone without regressing Shipping state.
    if ("IN_TRANSIT".equals(current) && "PICKED_UP".equals(next)) {
      publishStatus(shipment, next, null, null, null, now);
      return;
    }

    shipment.setStatus(next);
    shipment.setUpdatedAt(now);
    shipments.save(shipment);
    publishStatus(shipment, next, reasonCode, reasonDescription,
        reasonCode == null ? null : "CARRIER", now);
  }

  private boolean recordTracking(ShipmentEntity shipment, String providerStatus,
      String status, Instant now, JsonNode payload) {
    try {
      String orderCode = payload == null ? "" : payload.path("OrderCode").asString("");
      String type = payload == null ? "" : payload.path("Type").asString("");
      String time = payload == null ? "" : payload.path("Time").asString("");
      String eventKey = orderCode + ":" + type + ":" + time;
      if (orderCode.isBlank() || type.isBlank() || time.isBlank()) {
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest((payload == null ? "{}" : payload.toString()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        eventKey = "fallback:" + java.util.HexFormat.of().formatHex(digest);
      }
      int inserted = jdbc.update("INSERT INTO shipment_tracking_events(id,shipment_id,provider,provider_status,shipment_status,occurred_at,payload,provider_event_key) " +
              "VALUES (?,?,?,?,?,?,?,?) ON CONFLICT (provider_event_key) DO NOTHING",
          UUID.randomUUID(), shipment.getId(), "GHN", providerStatus, status, now,
          payload == null ? "{}" : json.writeValueAsString(payload), eventKey);
      return inserted > 0;
    } catch (Exception ex) {
      throw new IllegalStateException("Could not persist/deduplicate carrier tracking history.", ex);
    }
  }

  private void publishStatus(ShipmentEntity shipment, String status, String reasonCode,
      String reasonDescription, String responsibleParty, Instant now) {
    try {
      Map<String, Object> eventPayload = new LinkedHashMap<>();
      eventPayload.put("orderId", shipment.getOrderId());
      eventPayload.put("shipmentId", shipment.getId());
      eventPayload.put("sellerId", shipment.getSellerId());
      if (shipment.getCustomerId() != null) eventPayload.put("customerId", shipment.getCustomerId());
      eventPayload.put("status", status);
      if (reasonCode != null) eventPayload.put("reasonCode", reasonCode);
      if (reasonDescription != null) eventPayload.put("reasonDescription", reasonDescription);
      if (responsibleParty != null) eventPayload.put("responsibleParty", responsibleParty);
      if (shipment.getCarrierOrderCode() != null) eventPayload.put("carrierOrderCode", shipment.getCarrierOrderCode());
      EventEnvelope<Map<String, Object>> envelope = EventEnvelope.of(
          statusTopic, "shipping-service", "SHIPMENT", shipment.getId(), eventPayload);
      jdbc.update("INSERT INTO shipping_outbox(aggregate_id,event_key,payload,created_at) VALUES (?,?,?,?)",
          shipment.getId(), statusTopic, json.writeValueAsString(envelope), now);
    } catch (Exception ex) {
      throw new IllegalStateException("Could not persist shipment status event.", ex);
    }
  }
}
