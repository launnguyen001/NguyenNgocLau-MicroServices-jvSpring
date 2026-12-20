package com.example.order_service.event.consumer;

import com.example.order_service.event.inbox.OrderInboxService;
import com.example.order_service.saga.service.OrderCancellationSagaService;
import com.example.order_service.saga.service.CheckoutSagaResultService;
import com.example.order_service.saga.service.SellerConfirmationSagaService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class InventoryReservationResultConsumer {
  private final ObjectMapper json;
  private final OrderInboxService inbox;
  private final CheckoutSagaResultService results;
  private final OrderCancellationSagaService cancellations;
  private final SellerConfirmationSagaService confirmations;

  public InventoryReservationResultConsumer(ObjectMapper json, OrderInboxService inbox,
      CheckoutSagaResultService results, OrderCancellationSagaService cancellations,
      SellerConfirmationSagaService confirmations) {
    this.json = json;
    this.inbox = inbox;
    this.results = results;
    this.cancellations = cancellations;
    this.confirmations = confirmations;
  }

  @KafkaListener(topics = "${app.events.inventory-reservation-result-topic:inventory.reserve.result.v1}",
      groupId = "${app.kafka.inventory-reservation-result-group-id:order-checkout-saga}")
  public void onResult(String raw) throws Exception {
    JsonNode envelope = json.readTree(raw);
    JsonNode payload = envelope.path("payload");
    UUID eventId = UUID.fromString(envelope.path("eventId").asString());
    String eventType = envelope.path("eventType").asString();
    String producer = envelope.path("producer").asString();
    UUID aggregateId = UUID.fromString(envelope.path("aggregateId").asString());
    UUID commandId = UUID.fromString(payload.path("commandId").asString());
    UUID sagaId = UUID.fromString(payload.path("sagaId").asString());
    UUID masterOrderId = UUID.fromString(payload.path("masterOrderId").asString());
    boolean success = payload.path("success").asBoolean();
    String action = payload.path("action").asString();

    inbox.processOnce(eventId, eventType, producer, aggregateId, raw, () -> {
      if ("RESERVE".equals(action)) {
        UUID sellerOrderId = UUID.fromString(payload.path("sellerOrderId").asString());
        UUID skuId = UUID.fromString(payload.path("skuId").asString());
        String reservationText = payload.path("reservationId").asString(null);
        UUID reservationId = reservationText == null ? null : UUID.fromString(reservationText);
        String failure = payload.path("failureReason").asString(null);
        results.handleReserveResult(commandId, sagaId, masterOrderId, sellerOrderId,
            skuId, success, reservationId, failure);
      } else if ("COMMIT".equals(action)) {
        UUID sellerOrderId = UUID.fromString(payload.path("sellerOrderId").asString());
        String failure = payload.path("failureReason").asString(null);
        confirmations.handleCommitResult(commandId, sellerOrderId, success, failure);
      } else if ("RELEASE".equals(action)) {
        String failure = payload.path("failureReason").asString(null);
        if (cancellations.ownsReleaseCommand(commandId)) {
          cancellations.handleReleaseResult(commandId, success, failure);
        } else {
          results.handleReleaseResult(commandId, sagaId, masterOrderId, success, failure);
        }
      }
    });
  }
}
