package com.example.order_service.event.publisher;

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
public class OrderOutboxPublisher {
  private static final Logger log = LoggerFactory.getLogger(OrderOutboxPublisher.class);
  private final JdbcTemplate jdbc;
  private final KafkaTemplate<String, String> kafka;
  private final String createdTopic;
  private final String cancelledTopic;
  private final String pickedUpTopic;
  public OrderOutboxPublisher(JdbcTemplate jdbc, KafkaTemplate<String,String> kafka,
    @Value("${app.events.order-created-topic}") String createdTopic,
    @Value("${app.events.order-cancelled-topic}") String cancelledTopic,
    @Value("${app.events.shipment-picked-up-topic:shipment.picked-up.v1}") String pickedUpTopic) {
    this.jdbc = jdbc; this.kafka = kafka; this.createdTopic = createdTopic; this.cancelledTopic = cancelledTopic; this.pickedUpTopic = pickedUpTopic;
  }
  @Scheduled(fixedDelayString = "${ORDER_OUTBOX_POLL_MILLIS:500}")
  @Transactional
  public void publishPending() {
    List<Map<String,Object>> rows = jdbc.queryForList(
      "SELECT id,aggregate_id,event_key,payload FROM order_outbox WHERE published_at IS NULL ORDER BY id LIMIT 50");
    for (var row : rows) {
      String topic = String.valueOf(row.get("event_key"));
      byte[] aggregate = (byte[]) row.get("aggregate_id");
      var buffer = java.nio.ByteBuffer.wrap(aggregate);
      String key = new UUID(buffer.getLong(), buffer.getLong()).toString();
      try {
        kafka.send(topic, key, (String) row.get("payload")).get(10, TimeUnit.SECONDS);
        jdbc.update("UPDATE order_outbox SET published_at=UTC_TIMESTAMP(6),attempts=attempts+1,last_error=NULL WHERE id=? AND published_at IS NULL", row.get("id"));
      } catch (Exception ex) {
        String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        jdbc.update("UPDATE order_outbox SET attempts=attempts+1,last_error=? WHERE id=? AND published_at IS NULL",
          message.length() > 1000 ? message.substring(0, 1000) : message, row.get("id"));
        log.warn("Could not publish order outbox event {} ({}); it will be retried.", row.get("id"), topic, ex);
        break;
      }
    }
  }
}
