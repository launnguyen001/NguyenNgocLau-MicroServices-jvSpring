package com.example.shipping_service.event.publisher;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ShippingOutboxPublisher {
  private static final Logger log = LoggerFactory.getLogger(ShippingOutboxPublisher.class);
  private final JdbcTemplate jdbc;private final KafkaTemplate<String,String> kafka;private final String topic;
  public ShippingOutboxPublisher(JdbcTemplate jdbc,KafkaTemplate<String,String> kafka,@Value("${app.events.shipment-picked-up-topic}") String topic){this.jdbc=jdbc;this.kafka=kafka;this.topic=topic;}
  @Scheduled(fixedDelayString="${SHIPPING_OUTBOX_POLL_MILLIS:500}") @Transactional
  public void publish(){
    var rows=jdbc.queryForList("SELECT id,aggregate_id,event_key,payload FROM shipping_outbox WHERE published_at IS NULL ORDER BY id LIMIT 50");
    for(var row:rows){
      String eventTopic=String.valueOf(row.get("event_key"));byte[] bytes=(byte[])row.get("aggregate_id");var b=java.nio.ByteBuffer.wrap(bytes);String key=new UUID(b.getLong(),b.getLong()).toString();
      try{kafka.send(eventTopic,key,(String)row.get("payload")).get(10,TimeUnit.SECONDS);jdbc.update("UPDATE shipping_outbox SET published_at=now(),attempts=attempts+1,last_error=NULL WHERE id=? AND published_at IS NULL",row.get("id"));}
      catch(Exception ex){String message=ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage();jdbc.update("UPDATE shipping_outbox SET attempts=attempts+1,last_error=? WHERE id=? AND published_at IS NULL",message.length()>1000?message.substring(0,1000):message,row.get("id"));log.warn("Could not publish shipping outbox event {} ({}); it will be retried.",row.get("id"),eventTopic,ex);break;}
    }
  }
}
