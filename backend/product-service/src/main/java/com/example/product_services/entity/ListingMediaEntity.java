package com.example.product_services.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "listing_media")
public class ListingMediaEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "listing_id", nullable = false)
  private UUID listingId;

  @Column(name = "media_type", nullable = false, length = 12)
  private String mediaType;

  @Column(name = "media_url", nullable = false)
  private String mediaUrl;

  @Column(name = "thumbnail_url")
  private String thumbnailUrl;

  @Column(name = "alt_text", length = 500)
  private String altText;

  @Column(name = "display_order", nullable = false)
  private int displayOrder;

  @Column(name = "is_primary", nullable = false)
  private boolean primary;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public ListingMediaEntity() {}

  public UUID getId() {
    return id;
  }

  public UUID getListingId() {
    return listingId;
  }

  public void setListingId(UUID v) {
    listingId = v;
  }

  public String getMediaType() {
    return mediaType;
  }

  public void setMediaType(String v) {
    mediaType = v;
  }

  public String getMediaUrl() {
    return mediaUrl;
  }

  public void setMediaUrl(String v) {
    mediaUrl = v;
  }

  public String getThumbnailUrl() {
    return thumbnailUrl;
  }

  public void setThumbnailUrl(String v) {
    thumbnailUrl = v;
  }

  public String getAltText() {
    return altText;
  }

  public void setAltText(String v) {
    altText = v;
  }

  public int getDisplayOrder() {
    return displayOrder;
  }

  public void setDisplayOrder(int v) {
    displayOrder = v;
  }

  public boolean isPrimary() {
    return primary;
  }

  public void setPrimary(boolean v) {
    primary = v;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
