package com.example.product_services.controller;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.TopicPartitionInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/kafka")
public class AdminKafkaController {
  private final String bootstrapServers;
  private final tools.jackson.databind.ObjectMapper objectMapper;

  public AdminKafkaController(@Value("${spring.kafka.bootstrap-servers}") String bootstrapServers,
      tools.jackson.databind.ObjectMapper objectMapper) {
    this.bootstrapServers = bootstrapServers;
    this.objectMapper = objectMapper;
  }

  @GetMapping("/events")
  public Map<String, Object> recentEvents(@RequestParam(required = false) String topic,
      @RequestParam(defaultValue = "50") int limit) throws Exception {
    if (limit < 1 || limit > 100) throw new org.springframework.web.server.ResponseStatusException(
      org.springframework.http.HttpStatus.BAD_REQUEST, "limit must be between 1 and 100");

    Properties adminProperties = adminProperties("product-admin-event-browser");
    try (Admin admin = Admin.create(adminProperties)) {
      Set<String> names = admin.listTopics(new ListTopicsOptions().listInternal(false))
        .names().get(8, TimeUnit.SECONDS);
      if (topic != null && topic.isBlank()) throw new org.springframework.web.server.ResponseStatusException(
        org.springframework.http.HttpStatus.BAD_REQUEST, "topic cannot be blank");
      if (topic != null && !names.contains(topic)) throw new org.springframework.web.server.ResponseStatusException(
        org.springframework.http.HttpStatus.NOT_FOUND, "Kafka topic not found: " + topic);
      List<String> selectedTopics = names.stream().filter(name -> topic == null || topic.equals(name)).sorted().toList();
      Map<String, TopicDescription> descriptions = selectedTopics.isEmpty() ? Map.of()
        : admin.describeTopics(selectedTopics).allTopicNames().get(8, TimeUnit.SECONDS);
      List<TopicPartition> partitions = descriptions.values().stream()
        .flatMap(description -> description.partitions().stream()
          .map(partition -> new TopicPartition(description.name(), partition.partition())))
        .toList();
      Map<TopicPartition, OffsetSpec> earliestRequest = new HashMap<>();
      Map<TopicPartition, OffsetSpec> latestRequest = new HashMap<>();
      partitions.forEach(partition -> {
        earliestRequest.put(partition, OffsetSpec.earliest());
        latestRequest.put(partition, OffsetSpec.latest());
      });
      Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> earliest = partitions.isEmpty() ? Map.of()
        : admin.listOffsets(earliestRequest).all().get(8, TimeUnit.SECONDS);
      Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> latest = partitions.isEmpty() ? Map.of()
        : admin.listOffsets(latestRequest).all().get(8, TimeUnit.SECONDS);

      List<Map<String, Object>> events = new ArrayList<>();
      if (!partitions.isEmpty()) {
        Properties consumerProperties = new Properties();
        consumerProperties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        consumerProperties.put(ConsumerConfig.CLIENT_ID_CONFIG, "product-admin-event-browser");
        consumerProperties.put(ConsumerConfig.GROUP_ID_CONFIG, "product-admin-event-browser-readonly");
        consumerProperties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        consumerProperties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        consumerProperties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        consumerProperties.put(ConsumerConfig.REQUEST_TIMEOUT_MS_CONFIG, "5000");
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerProperties)) {
          consumer.assign(partitions);
          int perPartitionWindow = Math.max(1, Math.min(limit,
            (int) Math.ceil((double) limit / Math.max(1, partitions.size())) + 2));
          for (TopicPartition partition : partitions) {
            long first = earliest.get(partition).offset();
            long end = latest.get(partition).offset();
            consumer.seek(partition, Math.max(first, end - perPartitionWindow));
          }
          int maxRead = Math.min(4000, limit + (2 * partitions.size()));
          for (int attempt = 0; attempt < 4 && events.size() < maxRead; attempt++) {
            var records = consumer.poll(java.time.Duration.ofMillis(500));
            if (records.isEmpty()) break;
            for (ConsumerRecord<String, String> record : records) {
              events.add(eventSummary(record));
              if (events.size() >= maxRead) break;
            }
          }
        }
      }
      events.sort(Comparator.comparingLong((Map<String, Object> event) -> ((Number) event.get("kafkaTimestamp")).longValue())
        .thenComparingInt(event -> ((Number) event.get("partition")).intValue())
        .thenComparingLong(event -> ((Number) event.get("offset")).longValue()).reversed());
      List<GroupListing> listings = admin.listGroups(ListGroupsOptions.forConsumerGroups()).all().get(8, TimeUnit.SECONDS).stream().toList();
      Map<String, Map<TopicPartition, Long>> committedByGroup = new HashMap<>();
      Map<String, String> groupStates = new HashMap<>();
      Map<String, Integer> groupMembers = new HashMap<>();
      Map<String, Set<String>> assignedGroupsByTopic = new HashMap<>();
      Map<String, Set<String>> committedGroupsByTopic = new HashMap<>();
      for (GroupListing listing : listings) {
        String groupId = listing.groupId();
        ConsumerGroupDescription group = admin.describeConsumerGroups(List.of(groupId))
          .describedGroups().get(groupId).get(8, TimeUnit.SECONDS);
        groupStates.put(groupId, group.groupState() == null ? "UNKNOWN" : group.groupState().toString());
        groupMembers.put(groupId, group.members().size());
        for (var member : group.members()) {
          member.assignment().topicPartitions().forEach(partition ->
            assignedGroupsByTopic.computeIfAbsent(partition.topic(), ignored -> new LinkedHashSet<>()).add(groupId));
        }
        Map<TopicPartition, OffsetAndMetadata> offsets = admin.listConsumerGroupOffsets(groupId)
          .partitionsToOffsetAndMetadata().get(8, TimeUnit.SECONDS);
        Map<TopicPartition, Long> groupOffsets = new HashMap<>();
        offsets.forEach((partition, metadata) -> {
          groupOffsets.put(partition, metadata.offset());
          committedGroupsByTopic.computeIfAbsent(partition.topic(), ignored -> new LinkedHashSet<>()).add(groupId);
        });
        committedByGroup.put(groupId, groupOffsets);
      }

      List<Map<String, Object>> recent = new ArrayList<>();
      Set<String> deadLetterEventIds = new HashSet<>();
      Set<String> deadLetterTopicKeys = new HashSet<>();
      events.stream().filter(event -> ((String) event.get("topic")).endsWith(".DLT")).forEach(event -> {
        if (event.get("eventId") != null) deadLetterEventIds.add((String) event.get("eventId"));
        if (event.get("key") != null) deadLetterTopicKeys.add(
          ((String) event.get("topic")).replaceFirst("\\.DLT$", "") + "|" + event.get("key"));
      });
      for (Map<String, Object> event : events.stream().limit(limit).toList()) {
        String eventTopic = (String) event.get("topic");
        TopicPartition partition = new TopicPartition(eventTopic, ((Number) event.get("partition")).intValue());
        long offset = ((Number) event.get("offset")).longValue();
        long end = latest.get(partition).offset();
        Set<String> expectedGroups = new LinkedHashSet<>(committedGroupsByTopic.getOrDefault(eventTopic, Set.of()));
        expectedGroups.addAll(assignedGroupsByTopic.getOrDefault(eventTopic, Set.of()));
        if (expectedGroups.isEmpty()) expectedGroups = defaultConsumerGroups(eventTopic);
        List<Map<String, Object>> progress = new ArrayList<>();
        String eventId = (String) event.get("eventId");
        boolean failedToDlt = eventTopic.endsWith(".DLT")
          || (eventId != null && deadLetterEventIds.contains(eventId))
          || (event.get("key") != null && deadLetterTopicKeys.contains(eventTopic + "|" + event.get("key")));
        for (String groupId : expectedGroups) {
          Long committed = committedByGroup.getOrDefault(groupId, Map.of()).get(partition);
          boolean done = committed != null && committed > offset;
          long lag = Math.max(0, end - (committed == null ? offset : committed));
          Map<String, Object> consumerProgress = new HashMap<>();
          consumerProgress.put("groupId", groupId);
          consumerProgress.put("state", groupStates.getOrDefault(groupId, "NO_COMMIT"));
          consumerProgress.put("members", groupMembers.getOrDefault(groupId, 0));
          consumerProgress.put("committedOffset", committed == null ? -1L : committed);
          consumerProgress.put("lag", lag);
          consumerProgress.put("status", done ? "DONE" : "WAITING");
          progress.add(consumerProgress);
        }
        boolean done = !progress.isEmpty() && progress.stream().allMatch(p -> "DONE".equals(p.get("status")));
        Map<String, Object> eventWithProgress = new LinkedHashMap<>(event);
        eventWithProgress.put("consumerProgress", progress);
        eventWithProgress.put("status", failedToDlt ? "FAILED" : progress.isEmpty() ? "UNTRACKED" : done ? "DONE" : "WAITING");
        recent.add(eventWithProgress);
      }
      long pending = recent.stream().filter(event -> "WAITING".equals(event.get("status"))).count();
      long completed = recent.stream().filter(event -> "DONE".equals(event.get("status"))).count();
      long failed = recent.stream().filter(event -> "FAILED".equals(event.get("status"))).count();
      Map<String, Object> response = new LinkedHashMap<>();
      response.put("topic", topic == null ? "ALL" : topic);
      response.put("status", "READ_ONLY_SNAPSHOT");
      response.put("publishedToKafka", true);
      response.put("limit", limit);
      response.put("returned", recent.size());
      response.put("pendingCount", pending);
      response.put("completedCount", completed);
      response.put("failedCount", failed);
      response.put("events", recent);
      response.put("sampledAt", Instant.now().toString());
      return response;
    } catch (org.springframework.web.server.ResponseStatusException ex) {
      throw ex;
    } catch (Exception ex) {
      Throwable root = ex;
      while (root.getCause() != null && root.getCause() != root) root = root.getCause();
      String message = root.getMessage();
      if (message == null || message.isBlank()) message = root.getClass().getSimpleName();
      throw new org.springframework.web.server.ResponseStatusException(
        org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Kafka event snapshot unavailable: " + message);
    }
  }

  private Set<String> defaultConsumerGroups(String topic) {
    if (topic.endsWith(".DLT")) return Set.of();
    if (topic.startsWith("user.") || topic.startsWith("seller.") || topic.startsWith("brand.")
        || topic.startsWith("category.") || topic.startsWith("product.") || topic.startsWith("listing.")) {
      return Set.of("chat-notification-consumers");
    }
    if (topic.startsWith("order.") || topic.startsWith("shipment.")) {
      Set<String> groups = new LinkedHashSet<>(List.of("chat-order-notifications"));
      if (topic.equals("order.created.v1") || topic.equals("order.cancelled.v1")) {
        groups.addAll(List.of("shipping-service", "order-email-notifications"));
      }
      if (topic.equals("shipment.status.v1")) groups.addAll(List.of("order-shipment-status", "order-email-notifications"));
      return groups;
    }
    return Set.of();
  }

  private Map<String, Object> eventSummary(ConsumerRecord<String, String> record) {
    Map<String, Object> event = new LinkedHashMap<>();
    event.put("topic", record.topic());
    event.put("partition", record.partition());
    event.put("offset", record.offset());
    event.put("kafkaTimestamp", record.timestamp());
    event.put("publishedToKafka", true);
    event.put("eventType", record.topic());
    if (record.key() != null) event.put("key", record.key());
    if (record.value() != null) {
      try {
        var json = objectMapper.readTree(record.value());
        copyText(json, event, "eventId");
        copyText(json, event, "eventType");
        copyText(json, event, "producer");
        copyText(json, event, "aggregateType");
        copyText(json, event, "aggregateId");
        copyText(json, event, "occurredAt");
      } catch (Exception ignored) {
        event.put("eventType", record.topic());
      }
    }
    return event;
  }

  private void copyText(tools.jackson.databind.JsonNode json, Map<String, Object> target, String key) {
    var value = json.get(key);
    if (value != null && !value.isNull() && value.isValueNode()) target.put(key, value.asString());
  }

  private Properties adminProperties(String clientId) {
    Properties properties = new Properties();
    properties.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
    properties.put(AdminClientConfig.CLIENT_ID_CONFIG, clientId);
    properties.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, "5000");
    properties.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, "8000");
    return properties;
  }

  @GetMapping("/overview")
  public Map<String, Object> overview() {
    Properties properties = new Properties();
    properties.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
    properties.put(AdminClientConfig.CLIENT_ID_CONFIG, "product-admin-kafka-monitor");
    properties.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, "5000");
    properties.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, "8000");
    try (Admin admin = Admin.create(properties)) {
      var nodes = admin.describeCluster().nodes().get(8, TimeUnit.SECONDS);
      var names = admin.listTopics(new ListTopicsOptions().listInternal(false)).names().get(8, TimeUnit.SECONDS);
      Map<String, TopicDescription> descriptions = names.isEmpty() ? Map.of()
        : admin.describeTopics(names).allTopicNames().get(8, TimeUnit.SECONDS);
      List<TopicPartition> allPartitions = descriptions.values().stream()
        .flatMap(description -> description.partitions().stream()
          .map(partition -> new TopicPartition(description.name(), partition.partition())))
        .toList();
      Map<TopicPartition, OffsetSpec> earliestRequests = new HashMap<>();
      Map<TopicPartition, OffsetSpec> latestRequests = new HashMap<>();
      allPartitions.forEach(partition -> {
        earliestRequests.put(partition, OffsetSpec.earliest());
        latestRequests.put(partition, OffsetSpec.latest());
      });
      Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> earliestOffsets = allPartitions.isEmpty() ? Map.of()
        : admin.listOffsets(earliestRequests).all().get(8, TimeUnit.SECONDS);
      Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> latestOffsets = allPartitions.isEmpty() ? Map.of()
        : admin.listOffsets(latestRequests).all().get(8, TimeUnit.SECONDS);
      List<Map<String, Object>> topics = new ArrayList<>();
      Map<String, List<Map<String, Object>>> topicConsumers = new HashMap<>();
      for (var entry : descriptions.entrySet()) {
        TopicDescription description = entry.getValue();
        List<Map<String, Object>> partitions = new ArrayList<>();
        long retainedOffsetCount = 0;
        for (TopicPartitionInfo partition : description.partitions()) {
          TopicPartition topicPartition = new TopicPartition(description.name(), partition.partition());
          ListOffsetsResult.ListOffsetsResultInfo earliest = earliestOffsets.get(topicPartition);
          ListOffsetsResult.ListOffsetsResultInfo latest = latestOffsets.get(topicPartition);
          long firstOffset = earliest == null ? 0 : earliest.offset();
          long latestOffset = latest == null ? firstOffset : latest.offset();
          long retained = Math.max(0, latestOffset - firstOffset);
          retainedOffsetCount += retained;
          partitions.add(Map.of(
            "partition", partition.partition(),
            "leader", partition.leader() == null ? "—" : partition.leader().id(),
            "replicas", partition.replicas().size(),
            "inSyncReplicas", partition.isr().size(),
            "underReplicated", partition.isr().size() < partition.replicas().size(),
            "firstOffset", firstOffset,
            "latestOffset", latestOffset,
            "retainedOffsets", retained
          ));
        }
        Map<String, Object> topic = new HashMap<>();
        topic.put("name", entry.getKey());
        topic.put("partitions", partitions);
        topic.put("producerService", producerService(entry.getKey()));
        topic.put("partitionCount", partitions.size());
        topic.put("retainedOffsetCount", retainedOffsetCount);
        topic.put("consumerGroups", List.of());
        topic.put("underReplicatedPartitions", partitions.stream()
          .filter(p -> Boolean.TRUE.equals(p.get("underReplicated"))).count());
        topics.add(topic);
      }
      topics.sort(Comparator.comparing(t -> (String) t.get("name")));

      List<GroupListing> listings = admin.listGroups(ListGroupsOptions.forConsumerGroups()).all().get(8, TimeUnit.SECONDS).stream().toList();
      List<Map<String, Object>> groups = new ArrayList<>();
      for (GroupListing listing : listings) {
        String groupId = listing.groupId();
        ConsumerGroupDescription group = admin.describeConsumerGroups(List.of(groupId)).describedGroups().get(groupId).get(8, TimeUnit.SECONDS);
        Map<TopicPartition, OffsetAndMetadata> committed = admin.listConsumerGroupOffsets(groupId).partitionsToOffsetAndMetadata().get(8, TimeUnit.SECONDS);
        long lag = 0;
        long progressTotal = 0;
        long progressCommitted = 0;
        List<Map<String, Object>> offsets = new ArrayList<>();
        for (var offset : committed.entrySet()) {
          long end = latestOffsets.getOrDefault(offset.getKey(), null) == null
            ? offset.getValue().offset() : latestOffsets.get(offset.getKey()).offset();
          long partitionLag = Math.max(0, end - offset.getValue().offset());
          lag += partitionLag;
          long first = earliestOffsets.getOrDefault(offset.getKey(), null) == null
            ? 0 : earliestOffsets.get(offset.getKey()).offset();
          long partitionSpan = Math.max(0, end - first);
          progressTotal += partitionSpan;
          progressCommitted += Math.max(0, Math.min(partitionSpan, offset.getValue().offset() - first));
          offsets.add(Map.of("topic", offset.getKey().topic(), "partition", offset.getKey().partition(),
            "committed", offset.getValue().offset(), "latest", end, "lag", partitionLag));
          List<Map<String, Object>> consumers = topicConsumers.computeIfAbsent(offset.getKey().topic(), ignored -> new ArrayList<>());
          Map<String, Object> consumerProgress = consumers.stream()
            .filter(progress -> groupId.equals(progress.get("groupId"))).findFirst().orElse(null);
          if (consumerProgress == null) {
            consumerProgress = new HashMap<>();
            consumerProgress.put("groupId", groupId);
            consumerProgress.put("lag", 0L);
            consumerProgress.put("progressTotal", 0L);
            consumerProgress.put("progressCommitted", 0L);
            consumerProgress.put("committedPartitions", 0);
            consumers.add(consumerProgress);
          }
          consumerProgress.put("lag", ((Number) consumerProgress.get("lag")).longValue() + partitionLag);
          consumerProgress.put("progressTotal", ((Number) consumerProgress.get("progressTotal")).longValue() + partitionSpan);
          consumerProgress.put("progressCommitted", ((Number) consumerProgress.get("progressCommitted")).longValue()
            + Math.max(0, Math.min(partitionSpan, offset.getValue().offset() - first)));
          consumerProgress.put("committedPartitions", ((Number) consumerProgress.get("committedPartitions")).intValue() + 1);
        }
        groups.add(Map.of("groupId", groupId, "state", group.groupState() == null ? "UNKNOWN" : group.groupState().toString(), "members", group.members().size(),
          "lag", lag, "progressPercent", progressTotal == 0 ? 0 : Math.round(progressCommitted * 100.0 / progressTotal),
          "partitions", offsets));
      }
      groups.sort(Comparator.comparing(g -> (String) g.get("groupId")));
      for (Map<String, Object> topic : topics) {
        List<Map<String, Object>> consumers = topicConsumers.getOrDefault((String) topic.get("name"), List.of());
        topic.put("consumerGroups", consumers.stream()
          .sorted(Comparator.comparing(progress -> (String) progress.get("groupId"))).toList());
        topic.put("totalConsumerLag", consumers.stream()
          .mapToLong(progress -> ((Number) progress.get("lag")).longValue()).sum());
        consumers.forEach(progress -> {
          long total = ((Number) progress.get("progressTotal")).longValue();
          long completed = ((Number) progress.get("progressCommitted")).longValue();
          progress.put("progressPercent", total == 0 ? 0 : Math.round(completed * 100.0 / total));
          progress.remove("progressTotal");
          progress.remove("progressCommitted");
        });
      }
      return Map.of("status", "CONNECTED", "bootstrapServers", bootstrapServers, "brokerCount", nodes.size(),
        "brokers", nodes.stream().map(n -> Map.of("id", n.id(), "host", n.host(), "port", n.port())).toList(),
        "topicCount", topics.size(), "topics", topics, "consumerGroups", groups, "sampledAt", Instant.now().toString());
    } catch (Exception ex) {
      Throwable root = ex;
      while (root.getCause() != null && root.getCause() != root) root = root.getCause();
      String message = root.getMessage();
      if (message == null || message.isBlank()) message = root.getClass().getSimpleName();
      return Map.of("status", "UNAVAILABLE", "bootstrapServers", bootstrapServers,
        "error", message, "sampledAt", Instant.now().toString());
    }
  }

  private String producerService(String topic) {
    if (topic.endsWith(".DLT")) return "dead-letter";
    if (topic.startsWith("user.") || topic.startsWith("seller.")) return "user-service";
    if (topic.startsWith("product.") || topic.startsWith("listing.")
        || topic.startsWith("brand.") || topic.startsWith("category.")) return "product-service";
    if (topic.startsWith("order.")) return "order-service";
    if (topic.startsWith("shipment.")) return "shipping-service";
    return "unknown / external";
  }
}
