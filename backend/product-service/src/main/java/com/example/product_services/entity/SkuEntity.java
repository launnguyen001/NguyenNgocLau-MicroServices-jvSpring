package com.example.product_services.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.sql.Types;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "skus")
public class SkuEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "listing_id", nullable = false)
  private UUID listingId;

  @Column(name = "seller_sku", nullable = false, length = 100)
  private String sellerSku;

  @Column(name = "price", nullable = false, precision = 19, scale = 4)
  private BigDecimal price;

  @Column(name = "currency", nullable = false, columnDefinition = "char(3)")
  @JdbcTypeCode(Types.CHAR)
  private String currency;

  @Column(name = "sku_status", nullable = false, length = 16)
  private String skuStatus = "ACTIVE";

  @Column(name = "warehouse_address_id")
  private UUID warehouseAddressId;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public SkuEntity() {}

  public UUID getId() {
    return id;
  }

  public UUID getListingId() {
    return listingId;
  }

  public void setListingId(UUID v) {
    listingId = v;
  }

  public String getSellerSku() {
    return sellerSku;
  }

  public void setSellerSku(String v) {
    sellerSku = v;
  }

  public BigDecimal getPrice() {
    return price;
  }

  public void setPrice(BigDecimal v) {
    price = v;
  }

  public String getCurrency() {
    return currency;
  }

  public void setCurrency(String v) {
    currency = v;
  }

  public String getSkuStatus() {
    return skuStatus;
  }

  public void setSkuStatus(String v) {
    skuStatus = v;
  }

  public UUID getWarehouseAddressId() {
    return warehouseAddressId;
  }

  public void setWarehouseAddressId(UUID v) {
    warehouseAddressId = v;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
