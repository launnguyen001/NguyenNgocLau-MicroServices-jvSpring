package com.example.order_service.controller;



import com.example.order_service.dto.OrderDtos;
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
  public OrderController(OrderApplicationService service) { this.service = service; }
  @PostMapping
  public ResponseEntity<OrderDtos.Response> create(@Valid @RequestBody OrderDtos.CreateRequest request,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    var result = service.create(request, idempotencyKey);
    return ResponseEntity.created(URI.create("/api/v1/orders/" + result.id())).body(result);
  }
  @GetMapping("/{id}")
  public OrderDtos.Response get(@PathVariable UUID id) { return service.get(id); }
  @PostMapping("/{id}/cancel")
  public OrderDtos.Response cancel(@PathVariable UUID id) { return service.cancel(id); }
}
