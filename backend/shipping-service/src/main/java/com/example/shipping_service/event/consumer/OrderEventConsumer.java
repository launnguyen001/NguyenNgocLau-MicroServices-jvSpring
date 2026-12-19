package com.example.shipping_service.event.consumer;

import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.repository.ShipmentRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OrderEventConsumer {
  private final ShipmentRepository shipments;
  private final ObjectMapper json;

  public OrderEventConsumer(ShipmentRepository shipments, ObjectMapper json) {
    this.shipments = shipments;
    this.json = json;
  }

  /**
   * A seller order is handed to Shipping only after the seller confirms it.
   * The unique (order_id, seller_id) constraint makes Kafka redelivery safe.
   */
  @KafkaListener(topics = "${app.events.order-confirmed-topic:order.confirmed.v1}")
  @Transactional
  public void orderConfirmed(String payload) throws Exception {
    JsonNode envelope = json.readTree(payload);
    JsonNode event = envelope.path("payload");
    if (!"CONFIRMED".equals(event.path("status").asString())) return;

    UUID orderId = UUID.fromString(event.path("orderId").asString());
    JsonNode address = event.path("address");
    MapBySeller itemsBySeller = groupItems(event.path("items"));

    for (var entry : itemsBySeller.entries().entrySet()) {
      if (shipments.existsByOrderIdAndSellerId(orderId, entry.getKey())) continue;

      ShipmentEntity shipment = new ShipmentEntity();
      shipment.setId(UUID.randomUUID());
      shipment.setOrderId(orderId);
      shipment.setCustomerId(UUID.fromString(event.path("customerId").asString()));
      shipment.setSellerId(entry.getKey());
      shipment.setProvider(event.path("shippingProvider").asString("GHN"));
      shipment.setShippingQuoteId(event.hasNonNull("shippingQuoteId")
          ? UUID.fromString(event.path("shippingQuoteId").asString()) : null);
      shipment.setShippingFee(event.path("shippingFee").asLong(0));
      // This is an internal hand-off state, not confirmation that GHN accepted
      // a carrier shipment. The carrier-create command/result is a separate step.
      shipment.setStatus("READY_FOR_CARRIER");
      shipment.setAddressSnapshot(json.writeValueAsString(address));
      shipment.setItemsSnapshot(json.writeValueAsString(entry.getValue()));
      shipment.setCreatedAt(Instant.now());
      shipment.setUpdatedAt(Instant.now());
      shipments.save(shipment);
    }
  }

  @KafkaListener(topics = "${app.events.order-cancelled-topic:order.cancelled.v1}")
  @Transactional
  public void orderCancelled(String payload) throws Exception {
    JsonNode envelope = json.readTree(payload);
    UUID orderId = UUID.fromString(envelope.path("payload").path("orderId").asString());
    for (ShipmentEntity shipment : shipments.findByOrderId(orderId)) {
      if (!Set.of("PICKED_UP", "IN_TRANSIT", "DELIVERED", "RETURNED").contains(shipment.getStatus())) {
        shipment.setStatus("CANCELLED");
        shipment.setUpdatedAt(Instant.now());
        shipments.save(shipment);
      }
    }
  }

  private MapBySeller groupItems(JsonNode items) {
    var grouped = new LinkedHashMap<UUID, List<JsonNode>>();
    for (JsonNode item : items) {
      UUID sellerId = UUID.fromString(item.path("sellerId").asString());
      grouped.computeIfAbsent(sellerId, ignored -> new ArrayList<>()).add(item);
    }
    return new MapBySeller(grouped);
  }

  private record MapBySeller(LinkedHashMap<UUID, List<JsonNode>> entries) {}
}
