package com.example.shipping_service.event.consumer;

import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.repository.ShipmentRepository;
import com.example.shipping_service.service.ShipmentCreationService;
import com.example.shipping_service.service.ShipmentCancellationService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import java.util.UUID;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderEventConsumer {
  private static final Logger log = LoggerFactory.getLogger(OrderEventConsumer.class);
  private final ShipmentRepository shipments;
  private final ShipmentCreationService creation;
  private final ShipmentCancellationService cancellations;
  private final ObjectMapper json;

  public OrderEventConsumer(ShipmentRepository shipments, ShipmentCreationService creation,
      ShipmentCancellationService cancellations, ObjectMapper json) {
    this.shipments = shipments; this.creation = creation; this.cancellations = cancellations; this.json = json;
  }

  /**
   * Shipment creation starts only after seller confirmation. A stable local
   * shipment UUID is sent to GHN as client_order_code for safe retry.
   */
  @KafkaListener(topics = "${app.events.order-confirmed-topic:order.confirmed.v1}")
  public void orderConfirmed(String payload) throws Exception {
    JsonNode envelope = json.readTree(payload);
    JsonNode event = envelope.path("payload");
    if (!"CONFIRMED".equals(event.path("status").asString())) return;

    UUID orderId = UUID.fromString(event.path("orderId").asString());
    UUID customerId = UUID.fromString(event.path("customerId").asString());
    UUID pickupAddressId = UUID.fromString(event.path("pickupAddressId").asString());
    UUID quoteId = UUID.fromString(event.path("shippingQuoteId").asString());
    JsonNode items = event.path("items");
    if (!items.isArray() || items.size() == 0) {
      log.error("Confirmed order {} has no shipment items; ignoring event.", orderId);
      return;
    }
    if (cancellations.isOrderCancelled(orderId)) return;
    UUID sellerId = UUID.fromString(items.get(0).path("sellerId").asString());
    for (JsonNode item : items) {
      if (!sellerId.equals(UUID.fromString(item.path("sellerId").asString()))) {
        throw new IllegalStateException("Seller order contains items from more than one seller.");
      }
    }

    ShipmentEntity shipment = shipments.findByOrderIdAndSellerId(orderId, sellerId).orElse(null);
    if (shipment == null) {
      shipment = new ShipmentEntity();
      shipment.setId(UUID.nameUUIDFromBytes(("shipment:" + orderId + ":" + sellerId).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
      shipment.setOrderId(orderId);
      shipment.setCustomerId(customerId);
      shipment.setSellerId(sellerId);
      shipment.setProvider(event.path("shippingProvider").asString("GHN"));
      shipment.setShippingQuoteId(quoteId);
      shipment.setShippingFee(event.path("shippingFee").asLong(0));
      shipment.setStatus("CREATE_PENDING");
      JsonNode address = event.path("address").deepCopy();
      ((ObjectNode) address).put("pickupAddressId", pickupAddressId.toString());
      shipment.setAddressSnapshot(json.writeValueAsString(address));
      shipment.setItemsSnapshot(json.writeValueAsString(items));
      shipment.setCreatedAt(Instant.now());
      shipment.setUpdatedAt(Instant.now());
      shipment = shipments.saveAndFlush(shipment);
    }
    if ("CREATE_PENDING".equals(shipment.getStatus()) || "READY_FOR_CARRIER".equals(shipment.getStatus())) creation.create(shipment.getId());
  }

  @KafkaListener(topics = "${app.events.order-cancelled-topic:order.cancelled.v1}")
  public void orderCancelled(String payload) throws Exception {
    JsonNode envelope = json.readTree(payload);
    JsonNode event = envelope.path("payload");
    UUID orderId = UUID.fromString(event.path("orderId").asString());
    UUID customerId = UUID.fromString(event.path("customerId").asString());
    cancellations.cancelFromOrderEvent(orderId, customerId);
  }
}
