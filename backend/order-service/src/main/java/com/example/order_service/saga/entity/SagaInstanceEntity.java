package com.example.order_service.saga.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "saga_instances")
public class SagaInstanceEntity {
  @Id
  @JdbcTypeCode(SqlTypes.BINARY)
  private UUID id;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "master_order_id", nullable = false, unique = true)
  private UUID masterOrderId;

  @Column(name = "saga_type", nullable = false, length = 48)
  private String sagaType = "CHECKOUT";

  @Column(nullable = false, length = 32)
  private String status = "STARTED";

  @Column(name = "current_step", length = 64)
  private String currentStep;

  @Column(name = "failure_code", length = 80)
  private String failureCode;

  @Column(name = "failure_reason", columnDefinition = "TEXT")
  private String failureReason;

  @Column(name = "started_at", nullable = false)
  private Instant startedAt;

  @Column(name = "completed_at")
  private Instant completedAt;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Version
  @Column(nullable = false)
  private long version;

  public SagaInstanceEntity() {}
  public UUID getId() { return id; }
  public void setId(UUID value) { id = value; }
  public UUID getMasterOrderId() { return masterOrderId; }
  public void setMasterOrderId(UUID value) { masterOrderId = value; }
  public String getSagaType() { return sagaType; }
  public void setSagaType(String value) { sagaType = value; }
  public String getStatus() { return status; }
  public void setStatus(String value) { status = value; }
  public String getCurrentStep() { return currentStep; }
  public void setCurrentStep(String value) { currentStep = value; }
  public String getFailureCode() { return failureCode; }
  public void setFailureCode(String value) { failureCode = value; }
  public String getFailureReason() { return failureReason; }
  public void setFailureReason(String value) { failureReason = value; }
  public Instant getStartedAt() { return startedAt; }
  public void setStartedAt(Instant value) { startedAt = value; }
  public Instant getCompletedAt() { return completedAt; }
  public void setCompletedAt(Instant value) { completedAt = value; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public long getVersion() { return version; }
}
