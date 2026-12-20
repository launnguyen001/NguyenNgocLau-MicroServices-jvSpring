package com.example.product_services.controller;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read-only, offset-based Kafka event browser.
 * Status is inferred from committed offsets; Kafka does not expose per-record business completion.
 */
@RestController
@RequestMapping("/api/v1/admin/kafka/events")
public class AdminKafkaEventPageController {
  private final String bootstrapServers;
  private final tools.jackson.databind.ObjectMapper mapper;

  public AdminKafkaEventPageController(
      @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers,
      tools.jackson.databind.ObjectMapper mapper) {
    this.bootstrapServers = bootstrapServers;
    this.mapper = mapper;
  }

  @GetMapping("/page")
  public Map<String, Object> page(
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size,
      @RequestParam(required = false) String producerService,
      @RequestParam(required = false) String status) {
    if (page < 0 || page > 49) throw badRequest("page must be between 0 and 49");
    if (size < 1 || size > 100) throw badRequest("size must be between 1 and 100");
    String normalizedStatus = status == null ? "ALL" : status.trim().toUpperCase(Locale.ROOT);
    if (!Set.of("ALL", "WAITING", "DONE", "FAILED", "UNTRACKED").contains(normalizedStatus))
      throw badRequest("Unsupported event status.");

    Properties adminProps = new Properties();
    adminProps.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
    adminProps.put(AdminClientConfig.CLIENT_ID_CONFIG, "product-admin-event-page");
    adminProps.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, "5000");
    adminProps.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, "10000");

    try (Admin admin = Admin.create(adminProps)) {
      Set<String> allNames = admin.listTopics(new ListTopicsOptions().listInternal(false))
          .names().get(8, TimeUnit.SECONDS);
      List<String> topics = allNames.stream()
          .filter(t -> producerService == null || producerService.isBlank()
              || producerService.equalsIgnoreCase(producerForTopic(t)))
          .sorted().toList();
      Map<String, TopicDescription> descriptions = topics.isEmpty() ? Map.of()
          : admin.describeTopics(topics).allTopicNames().get(8, TimeUnit.SECONDS);
      List<TopicPartition> partitions = descriptions.values().stream()
          .flatMap(d -> d.partitions().stream().map(p -> new TopicPartition(d.name(), p.partition())))
          .toList();

      Map<TopicPartition, OffsetSpec> earliestReq = new HashMap<>();
      Map<TopicPartition, OffsetSpec> latestReq = new HashMap<>();
      partitions.forEach(tp -> {
        earliestReq.put(tp, OffsetSpec.earliest());
        latestReq.put(tp, OffsetSpec.latest());
      });
      Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> earliest = partitions.isEmpty()
          ? Map.of() : admin.listOffsets(earliestReq).all().get(8, TimeUnit.SECONDS);
      Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> latest = partitions.isEmpty()
          ? Map.of() : admin.listOffsets(latestReq).all().get(8, TimeUnit.SECONDS);

      Map<String, Map<TopicPartition, Long>> committedByGroup = new HashMap<>();
      Map<String, String> groupStates = new HashMap<>();
      Map<String, Integer> groupMembers = new HashMap<>();
      for (GroupListing listing : admin.listGroups(ListGroupsOptions.forConsumerGroups()).all().get(8, TimeUnit.SECONDS)) {
        String groupId = listing.groupId();
        ConsumerGroupDescription description = admin.describeConsumerGroups(List.of(groupId))
            .describedGroups().get(groupId).get(8, TimeUnit.SECONDS);
        groupStates.put(groupId, description.groupState() == null ? "UNKNOWN" : description.groupState().toString());
        groupMembers.put(groupId, description.members().size());
        Map<TopicPartition, OffsetAndMetadata> offsets = admin.listConsumerGroupOffsets(groupId)
            .partitionsToOffsetAndMetadata().get(8, TimeUnit.SECONDS);
        Map<TopicPartition, Long> values = new HashMap<>();
        offsets.forEach((tp, offset) -> values.put(tp, offset.offset()));
        committedByGroup.put(groupId, values);
      }

      int windowPerPartition = Math.min(5000, Math.max(size + 50, (page + 1) * size + 50));
      List<Map<String, Object>> rawEvents = new ArrayList<>();
      if (!partitions.isEmpty()) {
        Properties consumerProps = new Properties();
        consumerProps.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        consumerProps.put(ConsumerConfig.CLIENT_ID_CONFIG, "product-admin-event-page-reader");
        consumerProps.put(ConsumerConfig.GROUP_ID_CONFIG, "product-admin-event-page-readonly");
        consumerProps.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        consumerProps.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        consumerProps.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        consumerProps.put(ConsumerConfig.REQUEST_TIMEOUT_MS_CONFIG, "5000");
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerProps)) {
          consumer.assign(partitions);
          Map<TopicPartition, Long> ends = new HashMap<>();
          Map<TopicPartition, Long> starts = new HashMap<>();
          for (TopicPartition tp : partitions) {
            long first = earliest.get(tp).offset();
            long end = latest.get(tp).offset();
            long start = Math.max(first, end - windowPerPartition);
            starts.put(tp, start);
            ends.put(tp, end);
            consumer.seek(tp, start);
          }
          for (int attempt = 0; attempt < 60; attempt++) {
            boolean complete = true;
            for (TopicPartition tp : partitions) {
              if (consumer.position(tp) < ends.get(tp)) { complete = false; break; }
            }
            if (complete) break;
            var records = consumer.poll(java.time.Duration.ofMillis(150));
            for (ConsumerRecord<String, String> record : records) {
              rawEvents.add(summarize(record));
            }
          }
          boolean olderRetained = starts.entrySet().stream()
              .anyMatch(e -> e.getValue() > earliest.get(e.getKey()).offset());
          rawEvents.sort(Comparator.comparingLong(
              (Map<String, Object> e) -> ((Number) e.get("kafkaTimestamp")).longValue())
              .thenComparing(e -> (String) e.get("topic"))
              .thenComparingInt(e -> ((Number) e.get("partition")).intValue())
              .thenComparingLong(e -> ((Number) e.get("offset")).longValue()).reversed());

          List<Map<String, Object>> enriched = new ArrayList<>();
          for (Map<String, Object> event : rawEvents) {
            String topic = (String) event.get("topic");
            TopicPartition tp = new TopicPartition(topic, ((Number) event.get("partition")).intValue());
            boolean dlt = topic.endsWith(".DLT");
            List<String> expectedGroups = expectedGroups(topic);
            List<Map<String, Object>> progress = new ArrayList<>();
            for (String groupId : expectedGroups) {
              Long committed = committedByGroup.getOrDefault(groupId, Map.of()).get(tp);
              boolean done = committed != null && committed > ((Number) event.get("offset")).longValue();
              long end = latest.get(tp).offset();
              Map<String, Object> item = new LinkedHashMap<>();
              item.put("groupId", groupId);
              item.put("state", groupStates.getOrDefault(groupId, "NO_COMMIT"));
              item.put("members", groupMembers.getOrDefault(groupId, 0));
              item.put("committedOffset", committed == null ? -1L : committed);
              item.put("lag", Math.max(0, end - (committed == null
                  ? ((Number) event.get("offset")).longValue() : committed)));
              item.put("status", done ? "DONE" : "WAITING");
              progress.add(item);
            }
            boolean done = !progress.isEmpty() && progress.stream().allMatch(p -> "DONE".equals(p.get("status")));
            String eventStatus = dlt ? "FAILED" : progress.isEmpty() ? "UNTRACKED" : done ? "DONE" : "WAITING";
            event.put("producerService", event.getOrDefault("producer", producerForTopic(topic)));
            event.put("consumerProgress", progress);
            event.put("status", eventStatus);
            if ("ALL".equals(normalizedStatus) || normalizedStatus.equals(eventStatus)) enriched.add(event);
          }
          int from = Math.min(enriched.size(), page * size);
          int to = Math.min(enriched.size(), from + size);
          List<Map<String, Object>> result = enriched.subList(from, to);
          Map<String, Object> response = new LinkedHashMap<>();
          response.put("status", "READ_ONLY_SNAPSHOT");
          response.put("page", page);
          response.put("size", size);
          response.put("returned", result.size());
          response.put("sampledMatching", enriched.size());
          response.put("hasNext", to < enriched.size() || olderRetained);
          response.put("producerService", producerService == null ? "ALL" : producerService);
          response.put("eventStatus", normalizedStatus);
          response.put("events", result);
          response.put("pendingCount", result.stream().filter(e -> "WAITING".equals(e.get("status"))).count());
          response.put("completedCount", result.stream().filter(e -> "DONE".equals(e.get("status"))).count());
          response.put("failedCount", result.stream().filter(e -> "FAILED".equals(e.get("status"))).count());
          response.put("sampledAt", Instant.now().toString());
          response.put("statusSemantics", "WAITING means no committed offset beyond this record; it may be queued or currently executing.");
          return response;
        }
      }
      Map<String, Object> empty = new LinkedHashMap<>();
      empty.put("status", "READ_ONLY_SNAPSHOT");
      empty.put("page", page);
      empty.put("size", size);
      empty.put("returned", 0);
      empty.put("sampledMatching", 0);
      empty.put("hasNext", false);
      empty.put("events", List.of());
      empty.put("pendingCount", 0);
      empty.put("completedCount", 0);
      empty.put("failedCount", 0);
      empty.put("sampledAt", Instant.now().toString());
      return empty;
    } catch (ResponseStatusException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
          "Kafka event page unavailable: " + rootMessage(ex), ex);
    }
  }

  private Map<String, Object> summarize(ConsumerRecord<String, String> record) {
    Map<String, Object> event = new LinkedHashMap<>();
    event.put("topic", record.topic());
    event.put("partition", record.partition());
    event.put("offset", record.offset());
    event.put("kafkaTimestamp", record.timestamp());
    event.put("eventType", record.topic());
    if (record.key() != null) event.put("key", record.key());
    if (record.value() != null) {
      try {
        var json = mapper.readTree(record.value());
        for (String key : List.of("eventId", "eventType", "producer", "aggregateType", "aggregateId", "occurredAt")) {
          var value = json.get(key);
          if (value != null && !value.isNull() && value.isValueNode()) event.put(key, value.asString());
        }
      } catch (Exception ignored) { }
    }
    return event;
  }

  private List<String> expectedGroups(String topic) {
    if (topic.endsWith(".DLT")) return List.of();
    if (topic.startsWith("user.") || topic.startsWith("seller.") || topic.startsWith("brand.")
        || topic.startsWith("category.") || topic.startsWith("product.") || topic.startsWith("listing."))
      return List.of("chat-notification-consumers");
    if (topic.startsWith("inventory.")) {
      if (topic.equals("inventory.reserve.command.v1")) return List.of("product-inventory-reservation");
      if (topic.equals("inventory.commit.command.v1")) return List.of("product-inventory-commit");
      if (topic.equals("inventory.release.command.v1")) return List.of("product-inventory-release");
      if (topic.equals("inventory.reserve.result.v1")) return List.of("order-checkout-saga");
      return List.of();
    }
    if (topic.startsWith("order.")) {
      Set<String> chatTopics = Set.of(
          "order.created.v1", "order.confirmed.v1", "order.packing.v1", "order.ready.v1",
          "order.cancel.requested.v1", "order.cancelled.v1", "order.cant-deliver.v1",
          "order.picked-up.v1", "order.in-transit.v1", "order.completed.v1", "order.returned.v1");
      List<String> groups = new ArrayList<>();
      if (chatTopics.contains(topic)) groups.add("chat-order-notifications");
      if (Set.of("order.confirmed.v1", "order.ready.v1", "order.cancelled.v1",
          "order.cant-deliver.v1").contains(topic)) groups.add("shipping-service");
      if (Set.of("order.created.v1", "order.cancelled.v1").contains(topic))
        groups.add("order-email-notifications");
      return groups;
    }
    if (topic.equals("shipment.status.v1"))
      return List.of("order-shipment-status", "order-email-notifications");
    return List.of();
  }

  private String producerForTopic(String topic) {
    if (topic.startsWith("user.") || topic.startsWith("seller.")) return "user-service";
    if (topic.startsWith("brand.") || topic.startsWith("category.") || topic.startsWith("product.") || topic.startsWith("listing."))
      return "product-service";
    if (topic.startsWith("order.")) return "order-service";
    if (topic.startsWith("shipment.")) return "shipping-service";
    if (topic.startsWith("chat.")) return "chat-service";
    return "unknown";
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  private String rootMessage(Throwable error) {
    Throwable root = error;
    while (root.getCause() != null && root.getCause() != root) root = root.getCause();
    return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
  }
}
