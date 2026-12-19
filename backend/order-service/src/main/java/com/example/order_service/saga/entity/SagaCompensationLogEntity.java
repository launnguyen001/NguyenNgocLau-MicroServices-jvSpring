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
@Table(name = "saga_compensation_logs")
public class SagaCompensationLogEntity {
  @Id
  @JdbcTypeCode(SqlTypes.BINARY)
  private UUID id;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "saga_id", nullable = false)
  private UUID sagaId;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "saga_step_id", nullable = false)
  private UUID sagaStepId;

  @Column(nullable = false, length = 64)
  private String action;

  @Column(nullable = false, length = 32)
  private String status = "PENDING";

  @Column(name = "retry_count", nullable = false)
  private int retryCount;

  @Column(name = "error_message", columnDefinition = "TEXT")
  private String errorMessage;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public SagaCompensationLogEntity() {}
  public UUID getId() { return id; }
  public void setId(UUID value) { id = value; }
  public UUID getSagaId() { return sagaId; }
  public void setSagaId(UUID value) { sagaId = value; }
  public UUID getSagaStepId() { return sagaStepId; }
  public void setSagaStepId(UUID value) { sagaStepId = value; }
  public String getAction() { return action; }
  public void setAction(String value) { action = value; }
  public String getStatus() { return status; }
  public void setStatus(String value) { status = value; }
  public int getRetryCount() { return retryCount; }
  public void setRetryCount(int value) { retryCount = value; }
  public String getErrorMessage() { return errorMessage; }
  public void setErrorMessage(String value) { errorMessage = value; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
}
