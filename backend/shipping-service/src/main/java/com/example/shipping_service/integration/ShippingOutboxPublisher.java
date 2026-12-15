package com.example.shipping_service.integration;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ShippingOutboxPublisher {
  private final JdbcTemplate jdbc;private final KafkaTemplate<String,String> kafka;private final String topic;
  public ShippingOutboxPublisher(JdbcTemplate jdbc,KafkaTemplate<String,String> kafka,@Value("${app.events.shipment-picked-up-topic}") String topic){this.jdbc=jdbc;this.kafka=kafka;this.topic=topic;}
  @Scheduled(fixedDelayString="${SHIPPING_OUTBOX_POLL_MILLIS:500}") @Transactional
  public void publish(){
    var rows=jdbc.queryForList("SELECT id,aggregate_id,event_key,payload FROM shipping_outbox WHERE published_at IS NULL ORDER BY id LIMIT 50");
    for(var row:rows){
      String eventTopic=String.valueOf(row.get("event_key"));byte[] bytes=(byte[])row.get("aggregate_id");var b=java.nio.ByteBuffer.wrap(bytes);String key=new UUID(b.getLong(),b.getLong()).toString();
      try{kafka.send(eventTopic,key,(String)row.get("payload")).get(10,TimeUnit.SECONDS);jdbc.update("UPDATE shipping_outbox SET published_at=now() WHERE id=? AND published_at IS NULL",row.get("id"));}
      catch(Exception ignored){break;}
    }
  }
}
