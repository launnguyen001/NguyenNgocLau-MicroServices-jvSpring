package com.example.product_services.flash_sale.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "flash_sale_lines")
public class FlashSaleLineEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "flash_sale_id", nullable = false)
  private UUID flashSaleId;

  @Column(name = "seller_id", nullable = false)
  private UUID sellerId;

  @Column(name = "sku_id", nullable = false)
  private UUID skuId;

  @Column(name = "registered_quantity", nullable = false)
  private long registeredQuantity;

  @Column(name = "sale_price", nullable = false, precision = 19, scale = 4)
  private BigDecimal salePrice;

  @Column(name = "currency", nullable = false, length = 3)
  private String currency = "VND";

  @Column(name = "status", nullable = false, length = 16)
  private String status = "PENDING";

  @Column(name = "approved_at")
  private Instant approvedAt;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public FlashSaleLineEntity() {}

  public UUID getId() { return id; }
  public UUID getFlashSaleId() { return flashSaleId; }
  public void setFlashSaleId(UUID v) { flashSaleId = v; }
  public UUID getSellerId() { return sellerId; }
  public void setSellerId(UUID v) { sellerId = v; }
  public UUID getSkuId() { return skuId; }
  public void setSkuId(UUID v) { skuId = v; }
  public long getRegisteredQuantity() { return registeredQuantity; }
  public void setRegisteredQuantity(long v) { registeredQuantity = v; }
  public BigDecimal getSalePrice() { return salePrice; }
  public void setSalePrice(BigDecimal v) { salePrice = v; }
  public String getCurrency() { return currency; }
  public void setCurrency(String v) { currency = v; }
  public String getStatus() { return status; }
  public void setStatus(String v) { status = v; }
  public Instant getApprovedAt() { return approvedAt; }
  public void setApprovedAt(Instant v) { approvedAt = v; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
}
