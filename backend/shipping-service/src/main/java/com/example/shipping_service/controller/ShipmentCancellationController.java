package com.example.shipping_service.controller;

import com.example.shipping_service.service.ShipmentCancellationService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/shipments/orders")
public class ShipmentCancellationController {
  private final ShipmentCancellationService cancellations;
  private final String internalToken;
  public ShipmentCancellationController(ShipmentCancellationService cancellations,
      @Value("${services.internal.token:}") String internalToken) {
    this.cancellations = cancellations; this.internalToken = internalToken;
  }

  @PostMapping("/{orderId}/cancel")
  public CancellationResponse cancel(@PathVariable UUID orderId,
      @RequestHeader(value="X-Internal-Service-Token", required=false) String token,
      @RequestBody CancellationRequest request) {
    authorize(token);
    if (request == null || request.customerId() == null)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Customer ID is required.");
    return new CancellationResponse(cancellations.cancelForCustomer(orderId, request.customerId()));
  }

  private void authorize(String supplied) {
    if (internalToken == null || internalToken.isBlank() || supplied == null ||
        !MessageDigest.isEqual(internalToken.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)))
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal service credentials.");
  }

  public record CancellationRequest(UUID customerId) {}
  public record CancellationResponse(boolean cancelled) {}
}
