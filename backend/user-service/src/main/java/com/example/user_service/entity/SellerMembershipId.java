package com.example.user_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class SellerMembershipId implements Serializable {

  @Column(name = "seller_id")
  private UUID sellerId;

  @Column(name = "user_id")
  private UUID userId;

  protected SellerMembershipId() {}

  public SellerMembershipId(UUID sellerId, UUID userId) {
    this.sellerId = sellerId;
    this.userId = userId;
  }

  public UUID getSellerId() {
    return sellerId;
  }

  public void setSellerId(UUID sellerId) {
    this.sellerId = sellerId;
  }

  public UUID getUserId() {
    return userId;
  }

  public void setUserId(UUID userId) {
    this.userId = userId;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof SellerMembershipId that)) return false;
    return (
      Objects.equals(sellerId, that.sellerId) &&
      Objects.equals(userId, that.userId)
    );
  }

  @Override
  public int hashCode() {
    return Objects.hash(sellerId, userId);
  }
}
