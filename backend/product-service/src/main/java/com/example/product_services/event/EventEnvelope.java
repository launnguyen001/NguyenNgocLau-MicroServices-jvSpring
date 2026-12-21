package com.example.product_services.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Canonical marketplace Kafka event envelope. Keep this schema identical across services. */
public record EventEnvelope<T>(UUID eventId, String eventType, int eventVersion, Instant occurredAt,
    String producer, String aggregateType, UUID aggregateId, T payload, Map<String, Object> recipient) {
  public static <T> EventEnvelope<T> of(String eventType, String producer, String aggregateType,
      UUID aggregateId, T payload, Map<String, Object> recipient) {
    return new EventEnvelope<>(UUID.randomUUID(), eventType, 1, Instant.now(), producer,
        aggregateType, aggregateId, payload, recipient);
  }
}
