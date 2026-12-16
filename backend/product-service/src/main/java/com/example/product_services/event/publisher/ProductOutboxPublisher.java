package com.example.product_services.event.publisher;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ProductOutboxPublisher {
  private static final Logger log = LoggerFactory.getLogger(ProductOutboxPublisher.class);
  private final JdbcTemplate jdbc;
  private final KafkaTemplate<String, String> kafka;

  public ProductOutboxPublisher(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka) {
    this.jdbc = jdbc;
    this.kafka = kafka;
  }

  @Scheduled(fixedDelayString = "${app.events.product-outbox-poll-ms:500}")
  @Transactional
  public void publishPending() {
    List<Map<String, Object>> rows = jdbc.queryForList("""
      SELECT id,event_type,aggregate_id,payload::text AS payload
      FROM product_outbox_events
      WHERE published_at IS NULL
      ORDER BY created_at,id
      LIMIT 50
      FOR UPDATE SKIP LOCKED
      """);
    for (Map<String, Object> row : rows) {
      UUID aggregateId = (UUID) row.get("aggregate_id");
      UUID eventId = (UUID) row.get("id");
      String eventType = String.valueOf(row.get("event_type"));
      try {
        kafka.send(eventType, aggregateId.toString(), String.valueOf(row.get("payload")))
          .get(10, TimeUnit.SECONDS);
        jdbc.update("""
          UPDATE product_outbox_events
          SET published_at=now(),attempts=attempts+1,last_error=NULL
          WHERE id=? AND published_at IS NULL
          """, eventId);
      } catch (Exception ex) {
        jdbc.update("""
          UPDATE product_outbox_events SET attempts=attempts+1,last_error=?
          WHERE id=? AND published_at IS NULL
          """, safeMessage(ex), eventId);
        log.warn("Could not publish product outbox event {} ({}); it will be retried.", eventId, eventType, ex);
        break;
      }
    }
  }

  private String safeMessage(Exception ex) {
    String message = ex.getMessage();
    if (message == null) return ex.getClass().getSimpleName();
    return message.length() > 1000 ? message.substring(0, 1000) : message;
  }
}
