package com.example.shipping_service.controller;



import com.example.shipping_service.service.CarrierStatusService;
import tools.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/shipping/webhooks")
public class CarrierWebhookController {
  private final CarrierStatusService service;
  private final String ghnSecret,ghtkSecret;
  public CarrierWebhookController(CarrierStatusService service,@Value("${services.ghn.webhook-secret}") String ghnSecret,
      @Value("${services.ghtk.webhook-secret}") String ghtkSecret){this.service=service;this.ghnSecret=ghnSecret;this.ghtkSecret=ghtkSecret;}
  @PostMapping("/ghn") public ResponseEntity<Void> ghn(@RequestHeader(value="X-Webhook-Secret",required=false) String secret,@RequestBody JsonNode payload){
    verify(secret,ghnSecret);String local=payload.path("ClientOrderCode").asText();String status=payload.path("Status").asText();
    try{service.ghn(UUID.fromString(local),status,payload);}catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"ClientOrderCode must contain the local shipment UUID.");}
    return ResponseEntity.ok().build();
  }
  @PostMapping("/ghtk") public ResponseEntity<Void> ghtk(@RequestParam String hash,@RequestParam("partner_id") String partnerId,@RequestParam("status_id") int statusId){
    verify(hash,ghtkSecret);
    try{service.ghtk(UUID.fromString(partnerId),statusId,tools.jackson.databind.node.JsonNodeFactory.instance.objectNode().put("partner_id",partnerId).put("status_id",statusId));}
    catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"partner_id must contain the local shipment UUID.");}
    return ResponseEntity.ok().build();
  }
  private void verify(String supplied,String expected){
    if(expected==null||expected.isBlank())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Carrier webhook secret is not configured.");
    if(supplied==null||!MessageDigest.isEqual(supplied.getBytes(StandardCharsets.UTF_8),expected.getBytes(StandardCharsets.UTF_8)))
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid carrier webhook credential.");
  }
}
