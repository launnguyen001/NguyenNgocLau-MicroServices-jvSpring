package com.example.order_service.entity;


import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "order_items")
public class OrderItemEntity {
  @Id @JdbcTypeCode(SqlTypes.BINARY) private UUID id;
  @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "order_id", nullable = false) private OrderEntity order;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "sku_id", nullable = false) private UUID skuId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "listing_id", nullable = false) private UUID listingId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "product_id") private UUID productId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "brand_id") private UUID brandId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "category_id") private UUID categoryId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "flash_sale_campaign_id") private UUID flashSaleCampaignId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "flash_sale_line_id") private UUID flashSaleLineId;
  @Column(name = "flash_sale_sale_price", precision = 19, scale = 4) private BigDecimal flashSaleSalePrice;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "seller_id", nullable = false) private UUID sellerId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "inventory_id", nullable = false) private UUID inventoryId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "reservation_id", nullable = true) private UUID reservationId;
  @Column(nullable = false) private long quantity;
  @Column(name = "unit_price", nullable = false, precision = 19, scale = 4) private BigDecimal unitPrice;
  @Column(nullable = false, length = 3) private String currency;
  @Column(name = "sku_label", nullable = false, length = 100) private String skuLabel;
  @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

  public OrderItemEntity() {}
  public UUID getId() { return id; }
  public void setId(UUID v) { id = v; }
  public OrderEntity getOrder() { return order; }
  public void setOrder(OrderEntity v) { order = v; }
  public UUID getSkuId() { return skuId; }
  public void setSkuId(UUID v) { skuId = v; }
  public UUID getListingId() { return listingId; }
  public void setListingId(UUID v) { listingId = v; }
  public UUID getProductId() { return productId; }
  public void setProductId(UUID v) { productId = v; }
  public UUID getBrandId() { return brandId; }
  public void setBrandId(UUID v) { brandId = v; }
  public UUID getCategoryId() { return categoryId; }
  public void setCategoryId(UUID v) { categoryId = v; }
  public UUID getFlashSaleCampaignId() { return flashSaleCampaignId; }
  public void setFlashSaleCampaignId(UUID v) { flashSaleCampaignId = v; }
  public UUID getFlashSaleLineId() { return flashSaleLineId; }
  public void setFlashSaleLineId(UUID v) { flashSaleLineId = v; }
  public BigDecimal getFlashSaleSalePrice() { return flashSaleSalePrice; }
  public void setFlashSaleSalePrice(BigDecimal v) { flashSaleSalePrice = v; }
  public UUID getSellerId() { return sellerId; }
  public void setSellerId(UUID v) { sellerId = v; }
  public UUID getInventoryId() { return inventoryId; }
  public void setInventoryId(UUID v) { inventoryId = v; }
  public UUID getReservationId() { return reservationId; }
  public void setReservationId(UUID v) { reservationId = v; }
  public long getQuantity() { return quantity; }
  public void setQuantity(long v) { quantity = v; }
  public BigDecimal getUnitPrice() { return unitPrice; }
  public void setUnitPrice(BigDecimal v) { unitPrice = v; }
  public String getCurrency() { return currency; }
  public void setCurrency(String v) { currency = v; }
  public String getSkuLabel() { return skuLabel; }
  public void setSkuLabel(String v) { skuLabel = v; }
}
