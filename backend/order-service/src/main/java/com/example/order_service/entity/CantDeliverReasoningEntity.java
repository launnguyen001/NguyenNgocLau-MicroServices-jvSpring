package com.example.order_service.entity;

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

/** Auditable reason and resolution history for a seller order that cannot proceed to delivery. */
@Entity
@Table(name = "cant_deliver_reasoning")
public class CantDeliverReasoningEntity {
  @Id
  @JdbcTypeCode(SqlTypes.BINARY)
  private UUID id;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @Column(name = "source_service", nullable = false, length = 32)
  private String sourceService;

  @Column(name = "responsible_party", nullable = false, length = 32)
  private String responsibleParty;

  @Column(name = "reason_code", nullable = false, length = 80)
  private String reasonCode;

  @Column(name = "reason_description", nullable = false, columnDefinition = "TEXT")
  private String reasonDescription;

  @Column(name = "resolution_status", nullable = false, length = 24)
  private String resolutionStatus = "PENDING";

  @Column(name = "resolution_action", length = 32)
  private String resolutionAction;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "resolved_at")
  private Instant resolvedAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public CantDeliverReasoningEntity() {}
  public UUID getId() { return id; }
  public void setId(UUID value) { id = value; }
  public UUID getOrderId() { return orderId; }
  public void setOrderId(UUID value) { orderId = value; }
  public String getSourceService() { return sourceService; }
  public void setSourceService(String value) { sourceService = value; }
  public String getResponsibleParty() { return responsibleParty; }
  public void setResponsibleParty(String value) { responsibleParty = value; }
  public String getReasonCode() { return reasonCode; }
  public void setReasonCode(String value) { reasonCode = value; }
  public String getReasonDescription() { return reasonDescription; }
  public void setReasonDescription(String value) { reasonDescription = value; }
  public String getResolutionStatus() { return resolutionStatus; }
  public void setResolutionStatus(String value) { resolutionStatus = value; }
  public String getResolutionAction() { return resolutionAction; }
  public void setResolutionAction(String value) { resolutionAction = value; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getResolvedAt() { return resolvedAt; }
  public void setResolvedAt(Instant value) { resolvedAt = value; }
  public Instant getUpdatedAt() { return updatedAt; }
}
