package com.example.order_service.event.consumer;

import com.example.order_service.event.inbox.OrderInboxService;
import com.example.order_service.service.OrderShippingStatusService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ShipmentEventConsumer {
  private final ObjectMapper json;
  private final OrderInboxService inbox;
  private final OrderShippingStatusService shippingStatus;

  public ShipmentEventConsumer(ObjectMapper json, OrderInboxService inbox,
      OrderShippingStatusService shippingStatus) {
    this.json = json;
    this.inbox = inbox;
    this.shippingStatus = shippingStatus;
  }

  @KafkaListener(topics = "${app.events.shipment-status-topic:shipment.status.v1}",
      groupId = "${app.kafka.shipment-status-group-id:order-shipment-status}")
  public void shipmentStatusChanged(String raw) throws Exception {
    JsonNode envelope = json.readTree(raw);
    JsonNode event = envelope.path("payload");
    UUID eventId = UUID.fromString(envelope.path("eventId").asString());
    String eventType = envelope.path("eventType").asString();
    String producer = envelope.path("producer").asString();
    UUID aggregateId = UUID.fromString(envelope.path("aggregateId").asString());
    UUID orderId = UUID.fromString(event.path("orderId").asString());

    inbox.processOnce(eventId, eventType, producer, aggregateId, raw, () ->
        shippingStatus.apply(orderId, event.path("status").asString(),
            event.path("reasonCode").asString(null),
            event.path("reasonDescription").asString(null),
            event.path("responsibleParty").asString(null)));
  }
}
