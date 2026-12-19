package com.example.order_service.controller;

import com.example.order_service.dto.OrderDtos;
import com.example.order_service.service.OrderOperationsService;
import com.example.order_service.service.OrderQueryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders/operations")
public class OrderOperationsController {
  private final OrderQueryService queries;
  private final OrderOperationsService operations;

  public OrderOperationsController(OrderQueryService queries, OrderOperationsService operations) {
    this.queries = queries;
    this.operations = operations;
  }

  @GetMapping
  public Page<?> list(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(required = false) UUID sellerId) {
    if (page < 0 || size < 1 || size > 100) {
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid pagination.");
    }
    return queries.operationsOrders(page, size, sellerId);
  }

  @PatchMapping("/{id}/status")
  public OrderDtos.Response updateSellerStatus(@PathVariable UUID id,
      @Valid @RequestBody StatusRequest request) {
    return operations.updateSellerStatus(id, request.status(), request.reasonCode(), request.reasonDescription());
  }

  @PatchMapping("/admin/{id}/status")
  public OrderDtos.Response updateAdminStatus(@PathVariable UUID id,
      @Valid @RequestBody StatusRequest request) {
    return operations.updateAdminStatus(id, request.status(), request.reasonCode(), request.reasonDescription());
  }

  public record StatusRequest(@NotBlank String status, String reasonCode, String reasonDescription) {}
}
