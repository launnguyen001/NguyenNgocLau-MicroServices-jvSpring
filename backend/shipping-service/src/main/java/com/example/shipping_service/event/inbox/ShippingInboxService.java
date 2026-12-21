package com.example.shipping_service.event.inbox;

import java.time.Instant;
import java.sql.Timestamp;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent event intake for Shipping Service.
 *
 * The inbox insert, business handler and PROCESSED update share the Shipping DB transaction.
 * Kafka should acknowledge the record only after this method returns successfully.
 */
@Service
public class ShippingInboxService {
  private final JdbcTemplate jdbc;

  public ShippingInboxService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional
  public boolean processOnce(UUID eventId, String eventType, String producer,
      UUID aggregateId, String payload, Runnable handler) {
    int inserted = jdbc.update("""
      INSERT INTO shipping_inbox
        (event_id, event_type, producer, aggregate_id, payload, status, received_at)
      VALUES (?, ?, ?, ?, ?, 'RECEIVED', ?)
      ON CONFLICT (event_id) DO NOTHING
      """,
      eventId, eventType, producer, aggregateId, payload, Timestamp.from(Instant.now()));

    if (inserted == 0) {
      return false;
    }

    handler.run();

    jdbc.update("""
      UPDATE shipping_inbox
      SET status = 'PROCESSED', processed_at = ?
      WHERE event_id = ? AND status = 'RECEIVED'
      """, Timestamp.from(Instant.now()), eventId);
    return true;
  }
}
