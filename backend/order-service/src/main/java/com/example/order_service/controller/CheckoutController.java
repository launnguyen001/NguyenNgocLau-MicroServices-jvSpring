package com.example.order_service.controller;

import com.example.order_service.dto.CheckoutDtos;
import com.example.order_service.saga.service.CheckoutSagaApplicationService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/checkouts")
public class CheckoutController {
  private final CheckoutSagaApplicationService checkouts;
  public CheckoutController(CheckoutSagaApplicationService checkouts) { this.checkouts = checkouts; }

  @PostMapping
  public ResponseEntity<CheckoutDtos.Response> create(@Valid @RequestBody CheckoutDtos.CreateRequest request,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    CheckoutDtos.Response response = checkouts.create(request, idempotencyKey);
    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .location(URI.create("/api/v1/checkouts/" + response.id()))
        .body(response);
  }

  @PostMapping("/{masterOrderId}/cancel")
  public CheckoutDtos.Response cancel(@PathVariable UUID masterOrderId) {
    return checkouts.cancel(masterOrderId);
  }

  @GetMapping("/{masterOrderId}")
  public CheckoutDtos.Response get(@PathVariable UUID masterOrderId) {
    return checkouts.get(masterOrderId);
  }
}
