package com.example.product_services.flash_sale.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Per-line allocation ledger: allocated units are earmarked from inventory.on_hand. */
@Entity
@Table(name = "flash_sale_allocations")
public class FlashSaleAllocationEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "line_id", nullable = false, unique = true)
  private UUID lineId;

  @Column(name = "inventory_id", nullable = false)
  private UUID inventoryId;

  @Column(name = "allocated_quantity", nullable = false)
  private long allocatedQuantity;

  @Column(name = "version", nullable = false)
  private long version;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public FlashSaleAllocationEntity() {}

  public UUID getId() { return id; }
  public UUID getLineId() { return lineId; }
  public void setLineId(UUID v) { lineId = v; }
  public UUID getInventoryId() { return inventoryId; }
  public void setInventoryId(UUID v) { inventoryId = v; }
  public long getAllocatedQuantity() { return allocatedQuantity; }
  public void setAllocatedQuantity(long v) { allocatedQuantity = v; }
  public long getVersion() { return version; }
  public void setVersion(long v) { version = v; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
}
