package com.example.order_service.controller;

import com.example.order_service.client.CheckoutClients;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderStatusHistoryController {
  private final JdbcTemplate jdbc;
  private final CheckoutClients clients;

  public OrderStatusHistoryController(JdbcTemplate jdbc, CheckoutClients clients) {
    this.jdbc = jdbc;
    this.clients = clients;
  }

  @GetMapping("/{orderId}/status-history")
  public List<StatusHistoryResponse> history(@PathVariable UUID orderId) {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (!(auth instanceof JwtAuthenticationToken jwt)) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated JWT is required.");
    }

    String customerHex = jdbc.query("SELECT HEX(customer_id) FROM customer_orders WHERE id=?",
        rs -> rs.next() ? rs.getString(1) : null, uuidBytes(orderId));
    if (customerHex == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found.");

    boolean admin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    UUID caller;
    try { caller = UUID.fromString(jwt.getToken().getSubject()); }
    catch (IllegalArgumentException ex) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid JWT subject.");
    }
    boolean customer = customerHex.equalsIgnoreCase(caller.toString().replace("-", ""));
    boolean seller = false;
    if (!admin && !customer && auth.getAuthorities().stream().anyMatch(a -> "ROLE_SELLER".equals(a.getAuthority()))) {
      List<String> orderSellers = jdbc.query("SELECT DISTINCT HEX(seller_id) FROM order_items WHERE order_id=?",
          (rs, row) -> rs.getString(1), uuidBytes(orderId));
      Object claim = jwt.getToken().getClaims().get("seller_ids");
      if (claim instanceof Collection<?> values) {
        for (Object value : values) {
          if (!(value instanceof String sellerId)) continue;
          String normalized = sellerId.replace("-", "");
          if (orderSellers.stream().anyMatch(id -> id.equalsIgnoreCase(normalized))
              && clients.hasSellerPermission(UUID.fromString(sellerId), caller, "order:read")) {
            seller = true;
            break;
          }
        }
      }
    }
    if (!admin && !customer && !seller) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot view this order history.");
    }

    return jdbc.query("""
        SELECT id, from_status, to_status, actor_type, event_type, note, created_at
        FROM order_status_history WHERE order_id=? ORDER BY created_at ASC, id ASC
        """, (rs, row) -> new StatusHistoryResponse(
          bytesUuid(rs.getBytes("id")),
          rs.getString("from_status"),
          rs.getString("to_status"),
          rs.getString("actor_type"),
          rs.getString("event_type"),
          rs.getString("note"),
          rs.getTimestamp("created_at").toInstant()
        ), uuidBytes(orderId));
  }

  private byte[] uuidBytes(UUID id) {
    return java.nio.ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
  }

  private UUID bytesUuid(byte[] bytes) {
    java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(bytes);
    return new UUID(buffer.getLong(), buffer.getLong());
  }

  public record StatusHistoryResponse(UUID id, String fromStatus, String toStatus,
      String actorType, String eventType, String note, Instant createdAt) {}
}
