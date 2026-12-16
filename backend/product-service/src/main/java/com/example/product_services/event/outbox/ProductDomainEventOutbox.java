package com.example.product_services.event.outbox;

import com.example.product_services.event.EventEnvelope;
import tools.jackson.databind.ObjectMapper;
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
    EventEnvelope<Map<String, Object>> envelope = EventEnvelope.of(
        eventType, "product-service", aggregateType, aggregateId, payload, recipient);
    try {
      jdbc.update("""
        INSERT INTO product_outbox_events(id,event_type,aggregate_type,aggregate_id,payload)
        VALUES (?,?,?,?,?::jsonb)
        """, envelope.eventId(), eventType, aggregateType, aggregateId,
        objectMapper.writeValueAsString(envelope));
      return envelope.eventId();
    } catch (Exception ex) {
      throw new IllegalStateException("Could not serialize product domain event.", ex);
    }
  }
}
