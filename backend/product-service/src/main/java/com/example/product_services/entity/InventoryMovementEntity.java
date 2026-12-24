package com.example.product_services.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "inventory_movements")
public class InventoryMovementEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "inventory_id", nullable = false)
  private UUID inventoryId;

  @Column(name = "reservation_id")
  private UUID reservationId;

  @Column(name = "movement_type", nullable = false, length = 20)
  private String movementType;

  @Column(name = "on_hand_delta", nullable = false)
  private long onHandDelta;

  @Column(name = "allocated_delta", nullable = false)
  private long allocatedDelta;

  @Column(name = "reserved_delta", nullable = false)
  private long reservedDelta;

  @Column(name = "flash_sale_line_id")
  private UUID flashSaleLineId;

  @Column(name = "campaign_id")
  private UUID campaignId;

  @Column(name = "reference_type", length = 40)
  private String referenceType;

  @Column(name = "reference_id")
  private UUID referenceId;

  @Column(name = "reason", length = 500)
  private String reason;

  @Column(name = "idempotency_key", length = 160)
  private String idempotencyKey;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  public InventoryMovementEntity() {}

  public UUID getId() {
    return id;
  }

  public UUID getInventoryId() {
    return inventoryId;
  }

  public void setInventoryId(UUID v) {
    inventoryId = v;
  }

  public UUID getReservationId() {
    return reservationId;
  }

  public void setReservationId(UUID v) {
    reservationId = v;
  }

  public String getMovementType() {
    return movementType;
  }

  public void setMovementType(String v) {
    movementType = v;
  }

  public long getOnHandDelta() {
    return onHandDelta;
  }

  public void setOnHandDelta(long v) {
    onHandDelta = v;
  }

  public long getAllocatedDelta() {
    return allocatedDelta;
  }

  public void setAllocatedDelta(long v) {
    allocatedDelta = v;
  }

  public long getReservedDelta() {
    return reservedDelta;
  }

  public UUID getFlashSaleLineId() {
    return flashSaleLineId;
  }

  public void setFlashSaleLineId(UUID v) {
    flashSaleLineId = v;
  }

  public UUID getCampaignId() {
    return campaignId;
  }

  public void setCampaignId(UUID v) {
    campaignId = v;
  }

  public void setReservedDelta(long v) {
    reservedDelta = v;
  }

  public String getReferenceType() {
    return referenceType;
  }

  public void setReferenceType(String v) {
    referenceType = v;
  }

  public UUID getReferenceId() {
    return referenceId;
  }

  public void setReferenceId(UUID v) {
    referenceId = v;
  }

  public String getReason() {
    return reason;
  }

  public void setReason(String v) {
    reason = v;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public void setIdempotencyKey(String v) {
    idempotencyKey = v;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
