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
    if ("picked".equals(value)) apply(shipmentId, "GHN", carrierStatus, "PICKED_UP", payload);
    else if (Set.of("storing", "transporting", "sorting", "delivering").contains(value))
      apply(shipmentId, "GHN", carrierStatus, "IN_TRANSIT", payload);
    else if ("delivered".equals(value)) apply(shipmentId, "GHN", carrierStatus, "DELIVERED", payload);
    else if (Set.of("return", "return_transporting", "return_sorting", "waiting_to_return").contains(value))
      apply(shipmentId, "GHN", carrierStatus, "IN_TRANSIT", payload);
    else if ("returned".equals(value)) apply(shipmentId, "GHN", carrierStatus, "RETURNED", payload);
    else if ("cancel".equals(value)) apply(shipmentId, "GHN", carrierStatus, "CANCELLED", payload);
  }

  private void apply(UUID shipmentId, String provider, String providerStatus, String next, JsonNode payload) {
    ShipmentEntity shipment = shipments.findById(shipmentId).orElse(null);
    if (shipment == null || !provider.equals(shipment.getProvider())) return;
    String current = shipment.getStatus();
    if (Set.of("CANCELLED", "DELIVERED", "RETURNED").contains(current) || next.equals(current)) return;
    Instant now = Instant.now();

    // A webhook may overtake the synchronous create response. Emit the missing
    // milestones first so Order sees CONFIRMED -> PACKING -> PICKUP/COMPLETED.
    if (Set.of("CREATE_PENDING", "READY_FOR_CARRIER").contains(current)
        && !"CANCELLED".equals(next)) {
      publishStatus(shipment, "CREATED", now);
    }
    if (Set.of("DELIVERED", "RETURNED").contains(next)
        && !Set.of("PICKED_UP", "IN_TRANSIT").contains(current)) {
      publishStatus(shipment, "PICKED_UP", now);
    }

    // An out-of-order "picked" callback after "transporting" must still be
    // relayed to Order as a pickup milestone without regressing Shipping state.
    if ("IN_TRANSIT".equals(current) && "PICKED_UP".equals(next)) {
      recordTracking(shipment, provider, providerStatus, next, now, payload);
      publishStatus(shipment, next, now);
      return;
    }

    shipment.setStatus(next);
    shipment.setUpdatedAt(now);
    shipments.save(shipment);
    recordTracking(shipment, provider, providerStatus, next, now, payload);
    publishStatus(shipment, next, now);
  }

  private void recordTracking(ShipmentEntity shipment, String provider, String providerStatus,
      String status, Instant now, JsonNode payload) {
    try {
      jdbc.update("INSERT INTO shipment_tracking_events(id,shipment_id,provider,provider_status,shipment_status,occurred_at,payload) VALUES (?,?,?,?,?,?,?)",
          UUID.randomUUID(), shipment.getId(), provider, providerStatus, status, now,
          payload == null ? "{}" : json.writeValueAsString(payload));
    } catch (Exception ex) {
      throw new IllegalStateException("Could not persist carrier tracking history.", ex);
    }
  }

  private void publishStatus(ShipmentEntity shipment, String status, Instant now) {
    try {
      Map<String, Object> eventPayload = new LinkedHashMap<>();
      eventPayload.put("orderId", shipment.getOrderId());
      eventPayload.put("shipmentId", shipment.getId());
      eventPayload.put("sellerId", shipment.getSellerId());
      if (shipment.getCustomerId() != null) eventPayload.put("customerId", shipment.getCustomerId());
      eventPayload.put("status", status);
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
