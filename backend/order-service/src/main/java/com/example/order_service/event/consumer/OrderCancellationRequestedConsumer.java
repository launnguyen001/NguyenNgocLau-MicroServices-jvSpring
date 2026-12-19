package com.example.order_service.event.consumer;

import com.example.order_service.event.inbox.OrderInboxService;
import com.example.order_service.saga.service.CheckoutSagaResultService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderCancellationRequestedConsumer {
  private final ObjectMapper json;
  private final OrderInboxService inbox;
  private final CheckoutSagaResultService saga;

  public OrderCancellationRequestedConsumer(ObjectMapper json, OrderInboxService inbox,
      CheckoutSagaResultService saga) {
    this.json = json;
    this.inbox = inbox;
    this.saga = saga;
  }

  @KafkaListener(topics = "${app.events.order-cancel-requested-topic:order.cancel.requested.v1}",
      groupId = "${app.kafka.order-cancellation-group-id:order-cancellation-saga}")
  public void onCancellationRequested(String raw) throws Exception {
    JsonNode envelope = json.readTree(raw);
    JsonNode payload = envelope.path("payload");
    UUID eventId = UUID.fromString(envelope.path("eventId").asString());
    String eventType = envelope.path("eventType").asString();
    String producer = envelope.path("producer").asString();
    UUID aggregateId = UUID.fromString(envelope.path("aggregateId").asString());
    inbox.processOnce(eventId, eventType, producer, aggregateId, raw, () ->
        saga.requestOrderCancellation(UUID.fromString(payload.path("orderId").asString()),
            payload.path("targetStatus").asString(), payload.path("actorType").asString(),
            payload.path("reasonCode").asString(), payload.path("reasonDescription").asString()));
  }
}
