package com.example.order_service.controller;

import com.example.order_service.entity.CantDeliverReasoningEntity;
import com.example.order_service.repository.CantDeliverReasoningRepository;
import com.example.order_service.repository.OrderRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/orders")
public class CantDeliverReasoningController {
  private final OrderRepository orders;
  private final CantDeliverReasoningRepository reasons;

  public CantDeliverReasoningController(OrderRepository orders, CantDeliverReasoningRepository reasons) {
    this.orders = orders; this.reasons = reasons;
  }

  @GetMapping("/{orderId}/cant-deliver-reasons")
  public List<ReasonResponse> list(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
    if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer authentication is required.");
    UUID customerId;
    try { customerId = UUID.fromString(jwt.getSubject()); }
    catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid customer subject."); }
    if (!orders.existsByIdAndCustomerId(orderId, customerId))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found.");
    return reasons.findByOrderIdOrderByCreatedAtDesc(orderId).stream().map(ReasonResponse::from).toList();
  }

  public record ReasonResponse(UUID id, String sourceService, String responsibleParty, String reasonCode,
      String reasonDescription, String resolutionStatus, String resolutionAction,
      Instant createdAt, Instant resolvedAt) {
    static ReasonResponse from(CantDeliverReasoningEntity e) {
      return new ReasonResponse(e.getId(), e.getSourceService(), e.getResponsibleParty(), e.getReasonCode(),
          e.getReasonDescription(), e.getResolutionStatus(), e.getResolutionAction(), e.getCreatedAt(), e.getResolvedAt());
    }
  }
}
