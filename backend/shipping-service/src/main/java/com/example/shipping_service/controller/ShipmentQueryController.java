package com.example.shipping_service.controller;



import com.example.shipping_service.repository.ShipmentRepository;
import com.example.shipping_service.entity.ShipmentEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shipments/orders")
public class ShipmentQueryController {
  private final ShipmentRepository shipments;
  public ShipmentQueryController(ShipmentRepository shipments){this.shipments=shipments;}
  @GetMapping("/{orderId}")
  public ShipmentTrackingResponse tracking(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
    if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer authentication is required.");
    UUID customerId;
    try { customerId = UUID.fromString(jwt.getSubject()); }
    catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid customer subject."); }
    ShipmentEntity shipment = shipments.findByOrderId(orderId).stream()
        .filter(s -> customerId.equals(s.getCustomerId())).findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shipment not found."));
    return new ShipmentTrackingResponse(shipment.getOrderId(), shipment.getProvider(), shipment.getCarrierOrderCode(),
        shipment.getStatus(), shipment.getFailureReasonCode(), shipment.getFailureReasonDescription(),
        shipment.getCreatedAt(), shipment.getUpdatedAt());
  }

  @GetMapping("/{orderId}/picked-up")
  public Map<String,Boolean> pickedUp(@PathVariable UUID orderId){
    return Map.of("pickedUp",shipments.existsByOrderIdAndStatusIn(orderId,List.of("PICKED_UP","IN_TRANSIT","RETURNING","DELIVERED","RETURNED")));
  }

  public record ShipmentTrackingResponse(UUID orderId, String provider, String carrierOrderCode,
      String status, String failureReasonCode, String failureReasonDescription,
      java.time.Instant createdAt, java.time.Instant updatedAt) {}
}
