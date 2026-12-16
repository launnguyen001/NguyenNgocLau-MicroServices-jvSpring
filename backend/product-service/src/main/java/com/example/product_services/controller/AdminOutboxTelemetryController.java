package com.example.product_services.controller;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only operational snapshot of this service's transactional outbox. */
@RestController
@RequestMapping("/api/v1/admin/kafka/outbox")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class AdminOutboxTelemetryController {
  private final JdbcTemplate jdbc;

  public AdminOutboxTelemetryController(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @GetMapping("/telemetry")
  public Map<String, Object> telemetry() {
    Map<String, Object> row = jdbc.queryForMap("""
      SELECT COUNT(*) AS total,
        COALESCE(SUM(CASE WHEN published_at IS NULL THEN 1 ELSE 0 END), 0) AS pending,
        COALESCE(SUM(CASE WHEN published_at IS NOT NULL THEN 1 ELSE 0 END), 0) AS published,
        COALESCE(SUM(CASE WHEN published_at IS NULL AND attempts > 0 THEN 1 ELSE 0 END), 0) AS failed,
        MIN(CASE WHEN published_at IS NULL THEN created_at END) AS oldest_pending_at,
        MAX(published_at) AS last_published_at
      FROM product_outbox_events
      """);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("service", "product-service");
    result.put("status", "AVAILABLE");
    result.put("total", number(row.get("total")));
    result.put("pending", number(row.get("pending")));
    result.put("published", number(row.get("published")));
    result.put("failed", number(row.get("failed")));
    result.put("oldestPendingAt", timestamp(row.get("oldest_pending_at")));
    result.put("lastPublishedAt", timestamp(row.get("last_published_at")));
    result.put("sampledAt", Instant.now().toString());
    return result;
  }

  private long number(Object value) {
    return value instanceof Number number ? number.longValue() : 0L;
  }

  private String timestamp(Object value) {
    if (value instanceof Timestamp timestamp) return timestamp.toInstant().toString();
    if (value instanceof java.time.OffsetDateTime timestamp) return timestamp.toInstant().toString();
    if (value instanceof java.time.LocalDateTime timestamp) return timestamp.toString();
    if (value instanceof java.time.Instant timestamp) return timestamp.toString();
    return null;
  }
}
