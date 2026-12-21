package com.example.product_services.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "listing_highlights")
public class ListingHighlightEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "listing_id", nullable = false)
  private UUID listingId;

  @Column(name = "content", nullable = false, length = 300)
  private String content;

  @Column(name = "display_order", nullable = false)
  private int displayOrder;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public ListingHighlightEntity() {}

  public UUID getId() {
    return id;
  }

  public UUID getListingId() {
    return listingId;
  }

  public void setListingId(UUID v) {
    listingId = v;
  }

  public String getContent() {
    return content;
  }

  public void setContent(String v) {
    content = v;
  }

  public int getDisplayOrder() {
    return displayOrder;
  }

  public void setDisplayOrder(int v) {
    displayOrder = v;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
