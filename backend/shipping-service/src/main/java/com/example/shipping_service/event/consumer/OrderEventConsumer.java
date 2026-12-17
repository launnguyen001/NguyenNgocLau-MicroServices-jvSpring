package com.example.shipping_service.event.consumer;



import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.repository.ShipmentRepository;
import tools.jackson.databind.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OrderEventConsumer {
  private final ShipmentRepository shipments;
  private final ObjectMapper json;
  public OrderEventConsumer(ShipmentRepository shipments,ObjectMapper json){this.shipments=shipments;this.json=json;}

  @KafkaListener(topics="${app.events.order-created-topic}")
  @Transactional
  public void orderCreated(String payload) throws Exception {
    JsonNode envelope=json.readTree(payload); JsonNode event=envelope.path("payload"); UUID orderId=UUID.fromString(event.path("orderId").asString());
    if(!"PENDING".equals(event.path("status").asString()))return;
    JsonNode address=event.path("address"); JsonNode items=event.path("items");
    Map<UUID,List<JsonNode>> bySeller=new LinkedHashMap<>();
    for(JsonNode item:items){UUID seller=UUID.fromString(item.path("sellerId").asString());bySeller.computeIfAbsent(seller,k->new ArrayList<>()).add(item);}
    for(var entry:bySeller.entrySet()){
      if(shipments.existsByOrderIdAndSellerId(orderId,entry.getKey()))continue;
      ShipmentEntity shipment=new ShipmentEntity();shipment.setId(UUID.randomUUID());shipment.setOrderId(orderId);
      shipment.setCustomerId(UUID.fromString(event.path("customerId").asString()));shipment.setSellerId(entry.getKey());
      shipment.setProvider(event.path("shippingProvider").asString("GHN"));
      shipment.setShippingQuoteId(event.hasNonNull("shippingQuoteId")?UUID.fromString(event.path("shippingQuoteId").asString()):null);
      shipment.setShippingFee(event.path("shippingFee").asLong(0));
      shipment.setStatus("READY_FOR_CARRIER");shipment.setAddressSnapshot(json.writeValueAsString(address));
      shipment.setItemsSnapshot(json.writeValueAsString(entry.getValue()));shipment.setCreatedAt(Instant.now());shipment.setUpdatedAt(Instant.now());
      shipments.save(shipment);
    }
  }

  @KafkaListener(topics="${app.events.order-cancelled-topic}")
  @Transactional
  public void orderCancelled(String payload) throws Exception {
    JsonNode envelope=json.readTree(payload); UUID orderId=UUID.fromString(envelope.path("payload").path("orderId").asString());
    for(ShipmentEntity shipment:shipments.findByOrderId(orderId)){
      if(!Set.of("PICKED_UP","IN_TRANSIT","DELIVERED").contains(shipment.getStatus())){
        shipment.setStatus("CANCELLED");shipment.setUpdatedAt(Instant.now());shipments.save(shipment);
      }
    }
  }
}
