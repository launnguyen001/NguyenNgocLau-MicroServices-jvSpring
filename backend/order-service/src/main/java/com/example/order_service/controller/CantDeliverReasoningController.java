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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@RestController
@RequestMapping("/api/v1/orders")
public class CantDeliverReasoningController {
  private final OrderRepository orders;
  private final CantDeliverReasoningRepository reasons;
  private final JdbcTemplate jdbc;

  public CantDeliverReasoningController(OrderRepository orders, CantDeliverReasoningRepository reasons, JdbcTemplate jdbc) {
    this.orders = orders; this.reasons = reasons; this.jdbc = jdbc;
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

  @GetMapping("/{orderId}/status-history")
  public List<StatusHistoryResponse> history(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
    if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer authentication is required.");
    UUID customerId;
    try { customerId = UUID.fromString(jwt.getSubject()); }
    catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid customer subject."); }
    var auth = SecurityContextHolder.getContext().getAuthentication();
    boolean admin = auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    var order = orders.findWithItemsById(orderId).orElseThrow(
        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
    boolean customer = order.getCustomerId().equals(customerId);
    boolean seller = false;
    if (auth instanceof JwtAuthenticationToken token
        && token.getAuthorities().stream().anyMatch(a -> "ROLE_SELLER".equals(a.getAuthority()))) {
      Object claim = token.getToken().getClaims().get("seller_ids");
      if (claim instanceof java.util.Collection<?> ids) {
        seller = order.getItems().stream().anyMatch(item ->
            ids.stream().anyMatch(id -> item.getSellerId().toString().equals(String.valueOf(id))));
      }
    }
    if (!admin && !customer && !seller)
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found.");
    return jdbc.query("SELECT from_status,to_status,actor_type,event_type,note,created_at FROM order_status_history WHERE order_id=? ORDER BY created_at ASC",
      (rs, row) -> new StatusHistoryResponse(rs.getString("from_status"), rs.getString("to_status"),
        rs.getString("actor_type"), rs.getString("event_type"), rs.getString("note"), rs.getTimestamp("created_at").toInstant()), uuidBytes(orderId));
  }

  private byte[] uuidBytes(UUID id) {
    return java.nio.ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
  }

  public record StatusHistoryResponse(String fromStatus, String toStatus, String actorType,
      String eventType, String note, Instant createdAt) {}

  public record ReasonResponse(UUID id, String sourceService, String responsibleParty, String reasonCode,
      String reasonDescription, String resolutionStatus, String resolutionAction,
      Instant createdAt, Instant resolvedAt) {
    static ReasonResponse from(CantDeliverReasoningEntity e) {
      return new ReasonResponse(e.getId(), e.getSourceService(), e.getResponsibleParty(), e.getReasonCode(),
          e.getReasonDescription(), e.getResolutionStatus(), e.getResolutionAction(), e.getCreatedAt(), e.getResolvedAt());
    }
  }
}
