package com.example.shipping_service.controller;

import com.example.shipping_service.service.ShipmentCancellationService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/shipments/orders")
public class ShipmentCancellationController {
  private final ShipmentCancellationService cancellations;
  public ShipmentCancellationController(ShipmentCancellationService cancellations) {
    this.cancellations = cancellations;
  }

  @PostMapping("/{orderId}/cancel")
  public CancellationResponse cancel(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
    if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer authentication is required.");
    UUID customerId;
    try { customerId = UUID.fromString(jwt.getSubject()); }
    catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid customer subject."); }
    return new CancellationResponse(cancellations.cancelForCustomer(orderId, customerId));
  }

  public record CancellationResponse(boolean cancelled) {}
}
