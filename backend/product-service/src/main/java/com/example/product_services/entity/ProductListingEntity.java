package com.example.product_services.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "product_listings")
public class ProductListingEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "product_id", nullable = false)
  private UUID productId;

  @Column(name = "seller_id", nullable = false)
  private UUID sellerId;

  @Column(name = "seller_display_name", length = 200)
  private String sellerDisplayName;

  @Column(name = "seller_slug", length = 180)
  private String sellerSlug;

  @Column(name = "title", length = 240)
  private String title;

  @Column(name = "description")
  private String description;

  @Column(name = "listing_status", nullable = false, length = 24)
  private String listingStatus = "DRAFT";

  @Column(name = "submitted_at")
  private Instant submittedAt;

  @Column(name = "reviewed_at")
  private Instant reviewedAt;

  @Column(name = "reviewed_by_user_id")
  private UUID reviewedByUserId;

  @Column(name = "rejection_reason")
  private String rejectionReason;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public ProductListingEntity() {}

  public UUID getId() { return id; }
  public UUID getProductId() { return productId; }
  public void setProductId(UUID v) { productId = v; }
  public UUID getSellerId() { return sellerId; }
  public void setSellerId(UUID v) { sellerId = v; }
  public String getSellerDisplayName() { return sellerDisplayName; }
  public void setSellerDisplayName(String v) { sellerDisplayName = v; }
  public String getSellerSlug() { return sellerSlug; }
  public void setSellerSlug(String v) { sellerSlug = v; }
  public String getTitle() { return title; }
  public void setTitle(String v) { title = v; }
  public String getDescription() { return description; }
  public void setDescription(String v) { description = v; }
  public String getListingStatus() { return listingStatus; }
  public void setListingStatus(String v) { listingStatus = v; }
  public Instant getSubmittedAt() { return submittedAt; }
  public void setSubmittedAt(Instant v) { submittedAt = v; }
  public Instant getReviewedAt() { return reviewedAt; }
  public void setReviewedAt(Instant v) { reviewedAt = v; }
  public UUID getReviewedByUserId() { return reviewedByUserId; }
  public void setReviewedByUserId(UUID v) { reviewedByUserId = v; }
  public String getRejectionReason() { return rejectionReason; }
  public void setRejectionReason(String v) { rejectionReason = v; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
}
