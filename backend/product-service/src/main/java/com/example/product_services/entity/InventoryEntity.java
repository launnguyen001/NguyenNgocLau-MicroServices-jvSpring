package com.example.product_services.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "inventories")
public class InventoryEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "sku_id", nullable = false, unique = true)
  private UUID skuId;

  @Column(name = "on_hand_quantity", nullable = false)
  private long onHandQuantity;

  // Meaning B: normal sellable pool, excluding earmarked (allocated) and reserved units.
  @Column(name = "allocated_quantity", nullable = false)
  private long allocatedQuantity;

  @Column(name = "reserved_quantity", nullable = false)
  private long reservedQuantity;

  @Column(name = "version", nullable = false)
  private long version;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public InventoryEntity() {}

  public UUID getId() {
    return id;
  }

  public UUID getSkuId() {
    return skuId;
  }

  public void setSkuId(UUID v) {
    skuId = v;
  }

  public long getOnHandQuantity() {
    return onHandQuantity;
  }

  public void setOnHandQuantity(long v) {
    onHandQuantity = v;
  }

  public long getAllocatedQuantity() {
    return allocatedQuantity;
  }

  public void setAllocatedQuantity(long v) {
    allocatedQuantity = v;
  }

  public long getReservedQuantity() {
    return reservedQuantity;
  }

  public void setReservedQuantity(long v) {
    reservedQuantity = v;
  }

  public long getVersion() {
    return version;
  }

  public void setVersion(long v) {
    version = v;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
