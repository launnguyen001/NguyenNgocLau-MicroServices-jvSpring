package com.example.order_service.saga.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "saga_steps")
public class SagaStepEntity {
  @Id
  @JdbcTypeCode(SqlTypes.BINARY)
  private UUID id;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "saga_id", nullable = false)
  private UUID sagaId;

  @Column(name = "step_key", nullable = false, length = 160)
  private String stepKey;

  @Column(name = "step_type", nullable = false, length = 40)
  private String stepType;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "seller_order_id")
  private UUID sellerOrderId;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "sku_id", nullable = false)
  private UUID skuId;

  @Column(name = "source_order", nullable = false, length = 16)
  private String sourceOrder = "NORMAL";

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "flash_sale_line_id")
  private UUID flashSaleLineId;

  @Column(nullable = false)
  private long quantity;

  @Column(nullable = false, length = 32)
  private String status = "PENDING";

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "reservation_id")
  private UUID reservationId;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "command_id", unique = true)
  private UUID commandId;

  @Column(name = "retry_count", nullable = false)
  private int retryCount;

  @Column(name = "last_error", columnDefinition = "TEXT")
  private String lastError;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public SagaStepEntity() {}
  public UUID getId() { return id; }
  public void setId(UUID value) { id = value; }
  public UUID getSagaId() { return sagaId; }
  public void setSagaId(UUID value) { sagaId = value; }
  public String getStepKey() { return stepKey; }
  public void setStepKey(String value) { stepKey = value; }
  public String getStepType() { return stepType; }
  public void setStepType(String value) { stepType = value; }
  public UUID getSellerOrderId() { return sellerOrderId; }
  public void setSellerOrderId(UUID value) { sellerOrderId = value; }
  public UUID getSkuId() { return skuId; }
  public void setSkuId(UUID value) { skuId = value; }
  public String getSourceOrder() { return sourceOrder; }
  public void setSourceOrder(String value) { sourceOrder = value; }
  public UUID getFlashSaleLineId() { return flashSaleLineId; }
  public void setFlashSaleLineId(UUID value) { flashSaleLineId = value; }
  public long getQuantity() { return quantity; }
  public void setQuantity(long value) { quantity = value; }
  public String getStatus() { return status; }
  public void setStatus(String value) { status = value; }
  public UUID getReservationId() { return reservationId; }
  public void setReservationId(UUID value) { reservationId = value; }
  public UUID getCommandId() { return commandId; }
  public void setCommandId(UUID value) { commandId = value; }
  public int getRetryCount() { return retryCount; }
  public void setRetryCount(int value) { retryCount = value; }
  public String getLastError() { return lastError; }
  public void setLastError(String value) { lastError = value; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
}
