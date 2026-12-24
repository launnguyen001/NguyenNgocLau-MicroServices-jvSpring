package com.example.order_service.controller;



import com.example.order_service.dto.OrderDtos;
import com.example.order_service.dto.CheckoutDtos;
import com.example.order_service.saga.service.CheckoutSagaApplicationService;
import com.example.order_service.service.OrderApplicationService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
  private final OrderApplicationService service;
  private final CheckoutSagaApplicationService checkouts;
  public OrderController(OrderApplicationService service, CheckoutSagaApplicationService checkouts) {
    this.service = service;
    this.checkouts = checkouts;
  }
  @PostMapping
  public ResponseEntity<CheckoutDtos.Response> create(@Valid @RequestBody OrderDtos.CreateRequest request,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    var result = checkouts.createLegacy(request, idempotencyKey);
    return ResponseEntity.accepted().location(URI.create("/api/v1/checkouts/" + result.id())).body(result);
  }
  @GetMapping("/{id}")
  public OrderDtos.Response get(@PathVariable UUID id) { return service.get(id); }
  @PostMapping("/{id}/cancel")
  public OrderDtos.Response cancel(@PathVariable UUID id) { return service.cancel(id); }
}
