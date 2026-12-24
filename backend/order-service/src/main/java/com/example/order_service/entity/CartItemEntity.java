package com.example.order_service.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "cart_items")
public class CartItemEntity {
  private static final UUID NORMAL_LINE_KEY = new UUID(0L, 0L);

  @Id @JdbcTypeCode(SqlTypes.BINARY) private UUID id;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "customer_id", nullable = false) private UUID customerId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "sku_id", nullable = false) private UUID skuId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "flash_sale_line_id", nullable = false, length = 16)
  private UUID flashSaleLineKey = NORMAL_LINE_KEY;
  @Column(nullable = false) private long quantity;
  @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
  @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;

  public CartItemEntity() {}

  public UUID getId() { return id; }
  public void setId(UUID v) { id = v; }
  public UUID getCustomerId() { return customerId; }
  public void setCustomerId(UUID v) { customerId = v; }
  public UUID getSkuId() { return skuId; }
  public void setSkuId(UUID v) { skuId = v; }
  public UUID getFlashSaleLineId() { return NORMAL_LINE_KEY.equals(flashSaleLineKey) ? null : flashSaleLineKey; }
  public UUID getFlashSaleLineKey() { return flashSaleLineKey == null ? NORMAL_LINE_KEY : flashSaleLineKey; }
  public void setFlashSaleLineId(UUID v) { flashSaleLineKey = v == null ? NORMAL_LINE_KEY : v; }
  public long getQuantity() { return quantity; }
  public void setQuantity(long v) { quantity = v; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
}
