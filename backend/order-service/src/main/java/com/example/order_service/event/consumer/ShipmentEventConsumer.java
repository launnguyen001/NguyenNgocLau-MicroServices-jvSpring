package com.example.order_service.event.consumer;

import com.example.order_service.repository.OrderPersistence;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ShipmentEventConsumer {
  private final ObjectMapper json;
  private final OrderPersistence persistence;
  public ShipmentEventConsumer(ObjectMapper json,OrderPersistence persistence){this.json=json;this.persistence=persistence;}
  @KafkaListener(topics="${app.events.shipment-status-topic:shipment.status.v1}", groupId="${app.kafka.shipment-status-group-id:order-shipment-status}")
  public void shipmentStatusChanged(String payload) throws Exception {
    var envelope = json.readTree(payload);
    var event = envelope.path("payload");
    UUID orderId=UUID.fromString(event.path("orderId").asString());
    persistence.markShippingStatus(orderId, event.path("status").asString(),
        event.path("reasonCode").asString(null), event.path("reasonDescription").asString(null),
        event.path("responsibleParty").asString(null));
  }
}
