package com.example.product_services.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ProductDomainEventOutbox {
  private final JdbcTemplate jdbc;
  private final ObjectMapper objectMapper;

  public ProductDomainEventOutbox(JdbcTemplate jdbc, ObjectMapper objectMapper) {
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
  }

  public UUID enqueue(String eventType, String aggregateType, UUID aggregateId,
      Map<String, Object> payload, Map<String, Object> recipient) {
    UUID eventId = UUID.randomUUID();
    Map<String, Object> envelope = new LinkedHashMap<>();
    envelope.put("eventId", eventId);
    envelope.put("eventType", eventType);
    envelope.put("eventVersion", 1);
    envelope.put("occurredAt", Instant.now());
    envelope.put("producer", "product-service");
    envelope.put("aggregateType", aggregateType);
    envelope.put("aggregateId", aggregateId);
    envelope.put("payload", payload);
    envelope.put("recipient", recipient);
    try {
      jdbc.update("""
        INSERT INTO product_outbox_events(id,event_type,aggregate_type,aggregate_id,payload)
        VALUES (?,?,?,?,?::jsonb)
        """, eventId, eventType, aggregateType, aggregateId, objectMapper.writeValueAsString(envelope));
      return eventId;
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Could not serialize product domain event.", ex);
    }
  }
}
