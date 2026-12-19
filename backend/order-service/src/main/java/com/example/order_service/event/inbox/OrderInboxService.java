package com.example.order_service.event.inbox;

import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional inbox guard for Kafka consumers.
 * Call processOnce from the listener's database transaction and acknowledge Kafka only after it returns.
 */
@Service
public class OrderInboxService {
  private final JdbcTemplate jdbc;

  public OrderInboxService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional
  public boolean processOnce(UUID eventId, String eventType, String producer,
      UUID aggregateId, String payload, Runnable handler) {
    int inserted = jdbc.update("""
      INSERT IGNORE INTO order_inbox
        (event_id, event_type, producer, aggregate_id, payload, received_at, status)
      VALUES (?, ?, ?, ?, ?, ?, 'RECEIVED')
      """,
      uuidBytes(eventId), eventType, producer, aggregateId == null ? null : uuidBytes(aggregateId),
      payload, Instant.now());

    if (inserted == 0) return false;

    handler.run();
    jdbc.update("""
      UPDATE order_inbox
      SET status='PROCESSED', processed_at=?
      WHERE event_id=? AND status='RECEIVED'
      """, Instant.now(), uuidBytes(eventId));
    return true;
  }

  private byte[] uuidBytes(UUID id) {
    return ByteBuffer.allocate(16)
      .putLong(id.getMostSignificantBits())
      .putLong(id.getLeastSignificantBits())
      .array();
  }
}
