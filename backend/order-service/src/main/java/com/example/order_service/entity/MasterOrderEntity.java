package com.example.order_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/** Checkout aggregate grouping seller orders created by one customer checkout. */
@Entity
@Table(name = "master_orders")
public class MasterOrderEntity {
  @Id
  @JdbcTypeCode(SqlTypes.BINARY)
  private UUID id;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "customer_id", nullable = false)
  private UUID customerId;

  @Column(nullable = false, length = 24)
  private String status;

  @Column(nullable = false, precision = 19, scale = 4)
  private BigDecimal subtotal;

  @Column(name = "shipping_total", nullable = false)
  private long shippingTotal;

  @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
  private BigDecimal totalAmount;

  @Column(nullable = false, length = 3)
  private String currency;

  @Column(name = "idempotency_key", nullable = false, length = 160)
  private String idempotencyKey;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public MasterOrderEntity() {}
  public UUID getId() { return id; }
  public void setId(UUID value) { id = value; }
  public UUID getCustomerId() { return customerId; }
  public void setCustomerId(UUID value) { customerId = value; }
  public String getStatus() { return status; }
  public void setStatus(String value) { status = value; }
  public BigDecimal getSubtotal() { return subtotal; }
  public void setSubtotal(BigDecimal value) { subtotal = value; }
  public long getShippingTotal() { return shippingTotal; }
  public void setShippingTotal(long value) { shippingTotal = value; }
  public BigDecimal getTotalAmount() { return totalAmount; }
  public void setTotalAmount(BigDecimal value) { totalAmount = value; }
  public String getCurrency() { return currency; }
  public void setCurrency(String value) { currency = value; }
  public String getIdempotencyKey() { return idempotencyKey; }
  public void setIdempotencyKey(String value) { idempotencyKey = value; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
}
