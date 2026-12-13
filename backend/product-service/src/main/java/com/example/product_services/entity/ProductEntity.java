package com.example.product_services.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "products")
public class ProductEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "brand_id", nullable = false)
  private UUID brandId;

  @Column(name = "category_id", nullable = false)
  private UUID categoryId;

  @Column(name = "name", nullable = false, length = 240)
  private String name;

  @Column(name = "slug", nullable = false, length = 260)
  private String slug;

  @Column(name = "description")
  private String description;

  @Column(name = "approval_status", nullable = false, length = 24)
  private String approvalStatus = "PENDING_REVIEW";

  @Column(name = "is_active", nullable = false)
  private boolean active = true;

  @Column(name = "submitted_by_seller_id")
  private UUID submittedBySellerId;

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

  public ProductEntity() {}

  public UUID getId() {
    return id;
  }

  public UUID getBrandId() {
    return brandId;
  }

  public void setBrandId(UUID v) {
    brandId = v;
  }

  public UUID getCategoryId() {
    return categoryId;
  }

  public void setCategoryId(UUID v) {
    categoryId = v;
  }

  public String getName() {
    return name;
  }

  public void setName(String v) {
    name = v;
  }

  public String getSlug() {
    return slug;
  }

  public void setSlug(String v) {
    slug = v;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String v) {
    description = v;
  }

  public String getApprovalStatus() {
    return approvalStatus;
  }

  public void setApprovalStatus(String approvalStatus) {
    this.approvalStatus = approvalStatus;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public UUID getSubmittedBySellerId() { return submittedBySellerId; }

  public void setSubmittedBySellerId(UUID submittedBySellerId) {
    this.submittedBySellerId = submittedBySellerId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setSubmittedAt(Instant submittedAt) {
    this.submittedAt = submittedAt;
  }

  public void setReviewedAt(Instant reviewedAt) {
    this.reviewedAt = reviewedAt;
  }

  public void setReviewedByUserId(UUID reviewedByUserId) {
    this.reviewedByUserId = reviewedByUserId;
  }

  public String getRejectionReason() { return rejectionReason; }

  public void setRejectionReason(String rejectionReason) {
    this.rejectionReason = rejectionReason;
  }
}
