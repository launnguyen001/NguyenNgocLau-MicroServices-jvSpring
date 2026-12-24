package com.example.product_services.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "inventory_reservations")
public class InventoryReservationEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "inventory_id", nullable = false)
  private UUID inventoryId;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @Column(name = "quantity", nullable = false)
  private long quantity;

  @Column(name = "source_order", nullable = false, length = 16)
  private String sourceOrder = "NORMAL";

  @Column(name = "flash_sale_line_id")
  private UUID flashSaleLineId;

  @Column(
    name = "idempotency_key",
    nullable = false,
    length = 160,
    unique = true
  )
  private String idempotencyKey;

  @Column(name = "reservation_status", nullable = false, length = 16)
  private String reservationStatus = "ACTIVE";

  @Column(name = "committed_at")
  private Instant committedAt;

  @Column(name = "released_at")
  private Instant releasedAt;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public InventoryReservationEntity() {}

  public UUID getId() {
    return id;
  }

  public UUID getInventoryId() {
    return inventoryId;
  }

  public void setInventoryId(UUID v) {
    inventoryId = v;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public void setOrderId(UUID v) {
    orderId = v;
  }

  public long getQuantity() {
    return quantity;
  }

  public void setQuantity(long v) {
    quantity = v;
  }

  public String getSourceOrder() {
    return sourceOrder;
  }

  public void setSourceOrder(String v) {
    sourceOrder = v;
  }

  public UUID getFlashSaleLineId() {
    return flashSaleLineId;
  }

  public void setFlashSaleLineId(UUID v) {
    flashSaleLineId = v;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public void setIdempotencyKey(String v) {
    idempotencyKey = v;
  }

  public String getReservationStatus() {
    return reservationStatus;
  }

  public void setReservationStatus(String v) {
    reservationStatus = v;
  }

  public Instant getCommittedAt() {
    return committedAt;
  }

  public void setCommittedAt(Instant v) {
    committedAt = v;
  }

  public Instant getReleasedAt() {
    return releasedAt;
  }

  public void setReleasedAt(Instant v) {
    releasedAt = v;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
