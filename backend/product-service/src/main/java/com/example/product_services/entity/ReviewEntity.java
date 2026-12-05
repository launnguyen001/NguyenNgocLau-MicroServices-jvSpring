package com.example.product_services.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "reviews")
public class ReviewEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "product_id", nullable = false)
  private UUID productId;

  @Column(name = "listing_id")
  private UUID listingId;

  @Column(name = "customer_id", nullable = false)
  private UUID customerId;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @Column(name = "rating", nullable = false)
  private short rating;

  @Column(name = "title", length = 200)
  private String title;

  @Column(name = "body")
  private String body;

  @Column(name = "review_status", nullable = false, length = 16)
  private String reviewStatus = "PENDING";

  @Column(name = "moderated_by_user_id")
  private UUID moderatedByUserId;

  @Column(name = "moderated_at")
  private Instant moderatedAt;

  @Column(name = "moderation_reason")
  private String moderationReason;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public ReviewEntity() {}

  public UUID getId() {
    return id;
  }

  public UUID getProductId() {
    return productId;
  }

  public void setProductId(UUID v) {
    productId = v;
  }

  public UUID getListingId() {
    return listingId;
  }

  public void setListingId(UUID v) {
    listingId = v;
  }

  public UUID getCustomerId() {
    return customerId;
  }

  public void setCustomerId(UUID v) {
    customerId = v;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public void setOrderId(UUID v) {
    orderId = v;
  }

  public short getRating() {
    return rating;
  }

  public void setRating(short v) {
    rating = v;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String v) {
    title = v;
  }

  public String getBody() {
    return body;
  }

  public void setBody(String v) {
    body = v;
  }

  public String getReviewStatus() {
    return reviewStatus;
  }

  public void setReviewStatus(String v) {
    reviewStatus = v;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
