package com.example.shipping_service.event.consumer;

import com.example.shipping_service.event.inbox.ShippingInboxService;
import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.repository.ShipmentRepository;
import com.example.shipping_service.service.ShipmentCancellationService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Kafka adapter for Order events. InboxService provides deduplication and the
 * transaction boundary; this class delegates accepted events to the business flow.
 */
@Component
public class OrderEventConsumer {
  private static final Logger log = LoggerFactory.getLogger(OrderEventConsumer.class);
  private final ShipmentRepository shipments;
  private final ShipmentCancellationService cancellations;
  private final ShippingInboxService inbox;
  private final ObjectMapper json;

  public OrderEventConsumer(ShipmentRepository shipments, ShipmentCancellationService cancellations,
      ShippingInboxService inbox, ObjectMapper json) {
    this.shipments = shipments;
    this.cancellations = cancellations;
    this.inbox = inbox;
    this.json = json;
  }

  @KafkaListener(topics = "${app.events.order-confirmed-topic:order.confirmed.v1}", groupId = "${spring.kafka.consumer.group-id:shipping-service}")
  public void orderConfirmed(String raw) throws Exception {
    processOrderEvent(raw, "AWAITING_SELLER");
  }

  @KafkaListener(topics = "${app.events.order-ready-topic:order.ready.v1}", groupId = "${spring.kafka.consumer.group-id:shipping-service}")
  public void orderReady(String raw) throws Exception {
    processOrderEvent(raw, "READY_FOR_HANDOVER");
  }

  private void processOrderEvent(String raw, String requestedStatus) throws Exception {
    JsonNode envelope = json.readTree(raw);
    JsonNode event = envelope.path("payload");
    UUID eventId = UUID.fromString(envelope.path("eventId").asString());
    String eventType = envelope.path("eventType").asString();
    String producer = envelope.path("producer").asString();
    UUID aggregateId = UUID.fromString(envelope.path("aggregateId").asString());
    log.info("Received order event for shipment: eventId={}, eventType={}, aggregateId={}, payloadStatus={}, payloadOrderId={}",
        eventId, eventType, aggregateId, event.path("status").asString(null), event.path("orderId").asString(null));

    boolean processed = inbox.processOnce(eventId, eventType, producer, aggregateId, raw,
        () -> createOrAdvanceShipment(event, requestedStatus));
    if (processed) {
      log.info("Processed order event for shipment: eventId={}, eventType={}, orderId={}, targetStatus={}",
          eventId, eventType, aggregateId, requestedStatus);
    } else {
      log.debug("Skipped duplicate order event: eventId={}, eventType={}, orderId={}",
          eventId, eventType, aggregateId);
    }
  }

  private void createOrAdvanceShipment(JsonNode event, String requestedStatus) {
    String orderStatus = event.path("status").asString();
    if ("AWAITING_SELLER".equals(requestedStatus) && !"CONFIRMED".equals(orderStatus)) {
      log.warn("Ignoring order.confirmed event with unexpected status: orderId={}, status={}", event.path("orderId").asString(null), orderStatus);
      return;
    }
    if ("READY_FOR_HANDOVER".equals(requestedStatus) && !"READY".equals(orderStatus)) {
      log.warn("Ignoring order.ready event with unexpected status: orderId={}, status={}", event.path("orderId").asString(null), orderStatus);
      return;
    }

    UUID orderId = UUID.fromString(event.path("orderId").asString());
    cancellations.lockOrderForShipmentCreation(orderId);
    UUID customerId = UUID.fromString(event.path("customerId").asString());
    String quoteIdValue = event.path("shippingQuoteId").asString(null);
    UUID quoteId = quoteIdValue == null || quoteIdValue.isBlank() ? null : UUID.fromString(quoteIdValue);
    JsonNode items = event.path("items");
    if (!items.isArray() || items.isEmpty()) {
      // Throw so the inbox transaction rolls back and Kafka can retry/DLQ the event.
      // A silent return would mark the event PROCESSED and permanently lose the shipment.
      throw new IllegalStateException("Order " + orderId + " has no shipment items; cannot create handoff record.");
    }
    UUID sellerId = UUID.fromString(items.get(0).path("sellerId").asString());
    for (JsonNode item : items) {
      if (!sellerId.equals(UUID.fromString(item.path("sellerId").asString()))) {
        throw new IllegalStateException("Seller order contains items from more than one seller.");
      }
    }
    if (cancellations.isOrderCancelled(orderId)) {
      log.warn("Skipping shipment creation because cancellation tombstone exists: orderId={}, eventStatus={}", orderId, orderStatus);
      return;
    }

    ShipmentEntity shipment = shipments.findLockedByOrderIdAndSellerId(orderId, sellerId).orElse(null);
    if (shipment == null) {
      shipment = new ShipmentEntity();
      shipment.setId(UUID.nameUUIDFromBytes(("shipment:" + orderId + ":" + sellerId)
          .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
      shipment.setOrderId(orderId);
      shipment.setCustomerId(customerId);
      shipment.setSellerId(sellerId);
      shipment.setProvider("ADMIN");
      shipment.setShippingQuoteId(quoteId);
      shipment.setShippingFee(event.path("shippingFee").asLong(0));
      shipment.setStatus(requestedStatus);
      shipment.setAddressSnapshot(serialize(event.path("address")));
      shipment.setItemsSnapshot(serialize(items));
      shipment.setCreatedAt(Instant.now());
      shipment.setUpdatedAt(Instant.now());
      shipments.saveAndFlush(shipment);
      log.info("Created shipment from order event: orderId={}, shipmentId={}, sellerId={}, status={}",
          orderId, shipment.getId(), sellerId, shipment.getStatus());
      return;
    }

    if ("READY_FOR_HANDOVER".equals(requestedStatus) && "AWAITING_SELLER".equals(shipment.getStatus())) {
      shipment.setStatus("READY_FOR_HANDOVER");
      shipment.setUpdatedAt(Instant.now());
      shipments.saveAndFlush(shipment);
      log.info("Shipment advanced for admin handover: orderId={}, shipmentId={}, sellerId={}, status={}",
          orderId, shipment.getId(), sellerId, shipment.getStatus());
    } else if ("READY_FOR_HANDOVER".equals(requestedStatus)
        && !"READY_FOR_HANDOVER".equals(shipment.getStatus())) {
      log.warn("Ignoring stale/non-forward shipment event: orderId={}, shipmentId={}, currentStatus={}, requestedStatus={}",
          orderId, shipment.getId(), shipment.getStatus(), requestedStatus);
    }
  }

  @KafkaListener(topics = "${app.events.order-cant-deliver-topic:order.cant-deliver.v1}", groupId = "${spring.kafka.consumer.group-id:shipping-service}")
  public void orderCantDeliver(String raw) throws Exception {
    JsonNode envelope = json.readTree(raw);
    JsonNode event = envelope.path("payload");
    UUID eventId = UUID.fromString(envelope.path("eventId").asString());
    String eventType = envelope.path("eventType").asString();
    String producer = envelope.path("producer").asString();
    UUID aggregateId = UUID.fromString(envelope.path("aggregateId").asString());

    inbox.processOnce(eventId, eventType, producer, aggregateId, raw, () -> {
      UUID orderId = UUID.fromString(event.path("orderId").asString());
      String customerText = event.path("customerId").asString(null);
      UUID customerId = customerText == null || customerText.isBlank() ? null : UUID.fromString(customerText);
      cancellations.cancelFromOrderEvent(orderId, customerId);
      log.info("Applied cannot-deliver event to shipment lifecycle: eventId={}, orderId={}", eventId, orderId);
    });
  }

  private String serialize(JsonNode node) {
    try {
      return json.writeValueAsString(node);
    } catch (Exception ex) {
      throw new IllegalStateException("Could not serialize shipment snapshot.", ex);
    }
  }

  @KafkaListener(topics = "${app.events.order-cancelled-topic:order.cancelled.v1}", groupId = "${spring.kafka.consumer.group-id:shipping-service}")
  public void orderCancelled(String raw) throws Exception {
    JsonNode envelope = json.readTree(raw);
    JsonNode event = envelope.path("payload");
    UUID eventId = UUID.fromString(envelope.path("eventId").asString());
    String eventType = envelope.path("eventType").asString();
    String producer = envelope.path("producer").asString();
    UUID aggregateId = UUID.fromString(envelope.path("aggregateId").asString());

    inbox.processOnce(eventId, eventType, producer, aggregateId, raw, () -> {
      UUID orderId = UUID.fromString(event.path("orderId").asString());
      UUID customerId = UUID.fromString(event.path("customerId").asString());
      cancellations.cancelFromOrderEvent(orderId, customerId);
    });
  }
}
