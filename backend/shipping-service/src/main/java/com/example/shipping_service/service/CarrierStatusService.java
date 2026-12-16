package com.example.shipping_service.service;

import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.event.EventEnvelope;
import com.example.shipping_service.repository.ShipmentRepository;
import tools.jackson.databind.*;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CarrierStatusService {
  private final ShipmentRepository shipments;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final String statusTopic;
  public CarrierStatusService(ShipmentRepository shipments,JdbcTemplate jdbc,ObjectMapper json,
      @Value("${app.events.shipment-status-topic:shipment.status.v1}") String statusTopic){
    this.shipments=shipments;this.jdbc=jdbc;this.json=json;this.statusTopic=statusTopic;
  }

  @Transactional
  public void ghn(UUID shipmentId,String carrierStatus,JsonNode payload){
    String value=carrierStatus==null?"":carrierStatus.toLowerCase(Locale.ROOT);
    if("picked".equals(value)) apply(shipmentId,"GHN",carrierStatus,"PICKED_UP",payload);
    else if(Set.of("storing","transporting","sorting","delivering").contains(value)) apply(shipmentId,"GHN",carrierStatus,"IN_TRANSIT",payload);
    else if("delivered".equals(value)) apply(shipmentId,"GHN",carrierStatus,"DELIVERED",payload);
    else if(Set.of("return","return_transporting","return_sorting","waiting_to_return").contains(value)) apply(shipmentId,"GHN",carrierStatus,"IN_TRANSIT",payload);
    else if("returned".equals(value)) apply(shipmentId,"GHN",carrierStatus,"RETURNED",payload);
    else if("cancel".equals(value)) apply(shipmentId,"GHN",carrierStatus,"CANCELLED",payload);
  }
  @Transactional
  public void ghtk(UUID shipmentId,int code,JsonNode payload){
    if(code==3) apply(shipmentId,"GHTK",Integer.toString(code),"PICKED_UP",payload);
    else if(code==4||code==9||code==10||code==20) apply(shipmentId,"GHTK",Integer.toString(code),"IN_TRANSIT",payload);
    else if(code==5||code==6) apply(shipmentId,"GHTK",Integer.toString(code),"DELIVERED",payload);
    else if(code==21) apply(shipmentId,"GHTK",Integer.toString(code),"RETURNED",payload);
    else if(code==-1) apply(shipmentId,"GHTK",Integer.toString(code),"CANCELLED",payload);
  }
  private void apply(UUID shipmentId,String provider,String providerStatus,String next,JsonNode payload){
    ShipmentEntity shipment=shipments.findById(shipmentId).orElse(null); if(shipment==null)return;
    if(!provider.equals(shipment.getProvider()))return;
    String current=shipment.getStatus();
    if(Set.of("CANCELLED","DELIVERED","RETURNED").contains(current))return;
    if("IN_TRANSIT".equals(current)&&Set.of("PICKED_UP","CANCELLED").contains(next))return;
    if("PICKED_UP".equals(current)&&"CANCELLED".equals(next))return;
    if(next.equals(current))return;
    Instant now=Instant.now(); shipment.setStatus(next);shipment.setUpdatedAt(now);shipments.save(shipment);
    try {
      jdbc.update("INSERT INTO shipment_tracking_events(id,shipment_id,provider,provider_status,shipment_status,occurred_at,payload) VALUES (?,?,?,?,?,?,?)",
        UUID.randomUUID(),shipmentId,provider,providerStatus,next,now,payload==null?"{}":json.writeValueAsString(payload));
      Map<String,Object> eventPayload = new LinkedHashMap<>();
      eventPayload.put("orderId", shipment.getOrderId());
      eventPayload.put("shipmentId", shipmentId);
      eventPayload.put("sellerId", shipment.getSellerId());
      if (shipment.getCustomerId() != null) eventPayload.put("customerId", shipment.getCustomerId());
      eventPayload.put("status", next);
      EventEnvelope<Map<String,Object>> envelope = EventEnvelope.of(
          statusTopic, "shipping-service", "SHIPMENT", shipmentId, eventPayload);
      jdbc.update("INSERT INTO shipping_outbox(aggregate_id,event_key,payload,created_at) VALUES (?,?,?,?)",
        shipment.getId(),statusTopic,json.writeValueAsString(envelope),now);
    } catch(Exception ex){throw new IllegalStateException("Could not persist shipment tracking event.",ex);}
  }
}
