package com.example.product_services.controller;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.TopicPartitionInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/kafka")
public class AdminKafkaController {
  private final String bootstrapServers;

  public AdminKafkaController(@Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
    this.bootstrapServers = bootstrapServers;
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
          long firstOffset = earliestOffsets.get(topicPartition).offset();
          long latestOffset = latestOffsets.get(topicPartition).offset();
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
        topics.add(Map.of("name", entry.getKey(), "partitions", partitions,
          "producerService", producerService(entry.getKey()),
          "partitionCount", partitions.size(),
          "retainedOffsetCount", retainedOffsetCount,
          "consumerGroups", List.of(),
          "underReplicatedPartitions", partitions.stream().filter(p -> Boolean.TRUE.equals(p.get("underReplicated"))).count()));
      }
      topics.sort(Comparator.comparing(t -> (String) t.get("name")));

      List<ConsumerGroupListing> listings = admin.listConsumerGroups().all().get(8, TimeUnit.SECONDS).stream().toList();
      List<Map<String, Object>> groups = new ArrayList<>();
      for (ConsumerGroupListing listing : listings) {
        String groupId = listing.groupId();
        ConsumerGroupDescription group = admin.describeConsumerGroups(List.of(groupId)).describedGroups().get(groupId).get(8, TimeUnit.SECONDS);
        Map<TopicPartition, OffsetAndMetadata> committed = admin.listConsumerGroupOffsets(groupId).partitionsToOffsetAndMetadata().get(8, TimeUnit.SECONDS);
        long lag = 0;
        List<Map<String, Object>> offsets = new ArrayList<>();
        for (var offset : committed.entrySet()) {
          long end = latestOffsets.getOrDefault(offset.getKey(), null) == null
            ? offset.getValue().offset() : latestOffsets.get(offset.getKey()).offset();
          long partitionLag = Math.max(0, end - offset.getValue().offset());
          lag += partitionLag;
          offsets.add(Map.of("topic", offset.getKey().topic(), "partition", offset.getKey().partition(),
            "committed", offset.getValue().offset(), "latest", end, "lag", partitionLag));
          List<Map<String, Object>> consumers = topicConsumers.computeIfAbsent(offset.getKey().topic(), ignored -> new ArrayList<>());
          Map<String, Object> consumerProgress = consumers.stream()
            .filter(progress -> groupId.equals(progress.get("groupId"))).findFirst().orElse(null);
          if (consumerProgress == null) {
            consumerProgress = new HashMap<>();
            consumerProgress.put("groupId", groupId);
            consumerProgress.put("lag", 0L);
            consumerProgress.put("committedPartitions", 0);
            consumers.add(consumerProgress);
          }
          consumerProgress.put("lag", ((Number) consumerProgress.get("lag")).longValue() + partitionLag);
          consumerProgress.put("committedPartitions", ((Number) consumerProgress.get("committedPartitions")).intValue() + 1);
        }
        groups.add(Map.of("groupId", groupId, "state", group.state().toString(), "members", group.members().size(),
          "lag", lag, "partitions", offsets));
      }
      groups.sort(Comparator.comparing(g -> (String) g.get("groupId")));
      for (Map<String, Object> topic : topics) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> consumers = topicConsumers.getOrDefault((String) topic.get("name"), List.of());
        topic.put("consumerGroups", consumers.stream()
          .sorted(Comparator.comparing(progress -> (String) progress.get("groupId"))).toList());
        topic.put("totalConsumerLag", consumers.stream()
          .mapToLong(progress -> ((Number) progress.get("lag")).longValue()).sum());
      }
      return Map.of("status", "CONNECTED", "bootstrapServers", bootstrapServers, "brokerCount", nodes.size(),
        "brokers", nodes.stream().map(n -> Map.of("id", n.id(), "host", n.host(), "port", n.port())).toList(),
        "topicCount", topics.size(), "topics", topics, "consumerGroups", groups, "sampledAt", Instant.now().toString());
    } catch (Exception ex) {
      return Map.of("status", "UNAVAILABLE", "bootstrapServers", bootstrapServers,
        "error", ex.getCause() == null ? ex.getMessage() : ex.getCause().getMessage(), "sampledAt", Instant.now().toString());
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
