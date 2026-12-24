package com.example.product_services.event.consumer;

import com.example.product_services.dto.InventoryReservationDtos;
import com.example.product_services.event.outbox.ProductDomainEventOutbox;
import com.example.product_services.repository.ProductCommandInboxRepository;
import com.example.product_services.service.InventoryReservationService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Executes inventory commands emitted by the Order checkout Saga.
 * Product remains the sole owner of Redis + PostgreSQL inventory consistency.
 * The command inbox + reservation + result outbox commit in one transaction so replays
 * never emit duplicate results or double-apply inventory changes.
 */
@Component
public class InventoryReservationCommandConsumer {
  private static final String RESULT_TOPIC = "inventory.reserve.result.v1";

  private final ObjectMapper json;
  private final InventoryReservationService reservations;
  private final ProductDomainEventOutbox outbox;
  private final ProductCommandInboxRepository inbox;

  public InventoryReservationCommandConsumer(ObjectMapper json,
      InventoryReservationService reservations, ProductDomainEventOutbox outbox,
      ProductCommandInboxRepository inbox) {
    this.json = json;
    this.reservations = reservations;
    this.outbox = outbox;
    this.inbox = inbox;
  }

  @Transactional
  @KafkaListener(topics = "${app.events.inventory-reserve-command-topic:inventory.reserve.command.v1}",
      groupId = "${app.kafka.inventory-reserve-group-id:product-inventory-reservation}")
  public void reserve(String raw) throws Exception {
    JsonNode command = json.readTree(raw).path("payload");
    UUID commandId = UUID.fromString(command.path("commandId").asString());
    UUID sagaId = UUID.fromString(command.path("sagaId").asString());
    UUID masterOrderId = UUID.fromString(command.path("masterOrderId").asString());
    UUID sellerOrderId = UUID.fromString(command.path("sellerOrderId").asString());
    UUID inventoryId = UUID.fromString(command.path("inventoryId").asString());
    UUID skuId = UUID.fromString(command.path("skuId").asString());
    long quantity = command.path("quantity").asLong();
    String idempotencyKey = command.path("idempotencyKey").asString();
    String sourceOrder = textOrNull(command, "sourceOrder");
    UUID flashSaleLineId = uuidOrNull(command, "flashSaleLineId");

    if (inbox.claim(commandId, "inventory.reserve.command.v1") == 0) return;

    Map<String, Object> result = baseResult("RESERVE", commandId, sagaId, masterOrderId, sellerOrderId, skuId);
    result.put("sourceOrder", sourceOrder == null ? "NORMAL" : sourceOrder);
    result.put("flashSaleLineId", flashSaleLineId);
    try {
      if (quantity <= 0) throw new IllegalArgumentException("Reservation quantity must be positive.");
      var reservation = reservations.reserve(new InventoryReservationDtos.CreateRequest(
          inventoryId, sellerOrderId, quantity, idempotencyKey, sourceOrder, flashSaleLineId));
      result.put("success", true);
      result.put("reservationId", reservation.id());
      result.put("reservationStatus", reservation.reservationStatus());
    } catch (RuntimeException ex) {
      result.put("success", false);
      result.put("failureCode", ex.getClass().getSimpleName());
      result.put("failureReason", safeMessage(ex));
    }
    outbox.enqueue(RESULT_TOPIC, "INVENTORY_RESERVATION", sellerOrderId, result,
        Map.of("service", "order-service"));
  }

  @Transactional
  @KafkaListener(topics = "${app.events.inventory-commit-command-topic:inventory.commit.command.v1}",
      groupId = "${app.kafka.inventory-commit-group-id:product-inventory-commit}")
  public void commit(String raw) throws Exception {
    JsonNode command = json.readTree(raw).path("payload");
    UUID commandId = UUID.fromString(command.path("commandId").asString());
    UUID sagaId = UUID.fromString(command.path("sagaId").asString());
    UUID masterOrderId = UUID.fromString(command.path("masterOrderId").asString());
    UUID sellerOrderId = UUID.fromString(command.path("sellerOrderId").asString());
    List<UUID> reservationIds = new ArrayList<>();
    command.path("reservationIds").forEach(node -> reservationIds.add(UUID.fromString(node.asString())));

    if (inbox.claim(commandId, "inventory.commit.command.v1") == 0) return;

    Map<String, Object> result = baseResult("COMMIT", commandId, sagaId, masterOrderId, sellerOrderId, null);
    result.put("reservationIds", reservationIds);
    String sourceOrder = textOrNull(command, "sourceOrder");
    if (sourceOrder != null) result.put("sourceOrder", sourceOrder);
    JsonNode reservationSources = command.path("reservationSources");
    if (reservationSources.isArray()) result.put("reservationSources", reservationSources);
    try {
      var committed = reservations.commitAll(reservationIds, sellerOrderId);
      result.put("success", true);
      result.put("reservationStatuses", committed.stream()
          .map(InventoryReservationDtos.Response::reservationStatus).toList());
    } catch (RuntimeException ex) {
      result.put("success", false);
      result.put("failureCode", ex.getClass().getSimpleName());
      result.put("failureReason", safeMessage(ex));
    }
    outbox.enqueue(RESULT_TOPIC, "INVENTORY_RESERVATION", sellerOrderId, result,
        Map.of("service", "order-service"));
  }

  @Transactional
  @KafkaListener(topics = "${app.events.inventory-release-command-topic:inventory.release.command.v1}",
      groupId = "${app.kafka.inventory-release-group-id:product-inventory-release}")
  public void release(String raw) throws Exception {
    JsonNode command = json.readTree(raw).path("payload");
    UUID commandId = UUID.fromString(command.path("commandId").asString());
    UUID sagaId = UUID.fromString(command.path("sagaId").asString());
    UUID masterOrderId = UUID.fromString(command.path("masterOrderId").asString());
    UUID sellerOrderId = UUID.fromString(command.path("sellerOrderId").asString());
    UUID skuId = UUID.fromString(command.path("skuId").asString());
    UUID reservationId = UUID.fromString(command.path("reservationId").asString());

    if (inbox.claim(commandId, "inventory.release.command.v1") == 0) return;

    Map<String, Object> result = baseResult("RELEASE", commandId, sagaId, masterOrderId, sellerOrderId, skuId);
    result.put("reservationId", reservationId);
    try {
      var released = reservations.release(reservationId);
      result.put("success", true);
      result.put("reservationStatus", released.reservationStatus());
      result.put("sourceOrder", released.sourceOrder());
      result.put("flashSaleLineId", released.flashSaleLineId());
    } catch (RuntimeException ex) {
      result.put("success", false);
      result.put("failureCode", ex.getClass().getSimpleName());
      result.put("failureReason", safeMessage(ex));
    }
    outbox.enqueue(RESULT_TOPIC, "INVENTORY_RESERVATION", sellerOrderId, result,
        Map.of("service", "order-service"));
  }

  private String textOrNull(JsonNode node, String field) {
    JsonNode value = node.path(field);
    return value.isNull() || value.isMissingNode() ? null : value.asString();
  }

  private UUID uuidOrNull(JsonNode node, String field) {
    String value = textOrNull(node, field);
    return value == null || value.isBlank() ? null : UUID.fromString(value);
  }

  private Map<String, Object> baseResult(String action, UUID commandId, UUID sagaId,
      UUID masterOrderId, UUID sellerOrderId, UUID skuId) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("action", action);
    result.put("commandId", commandId);
    result.put("sagaId", sagaId);
    result.put("masterOrderId", masterOrderId);
    result.put("sellerOrderId", sellerOrderId);
    result.put("skuId", skuId);
    return result;
  }

  private String safeMessage(RuntimeException ex) {
    String message = ex.getMessage();
    if (message == null || message.isBlank()) return ex.getClass().getSimpleName();
    return message.length() > 500 ? message.substring(0, 500) : message;
  }
}
