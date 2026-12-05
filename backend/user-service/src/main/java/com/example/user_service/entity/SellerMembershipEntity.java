package com.example.user_service.entity;

import com.example.user_service.enums.MembershipRole;
import com.example.user_service.enums.MembershipStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "seller_memberships")
public class SellerMembershipEntity {

  @EmbeddedId
  private SellerMembershipId id;

  @MapsId("sellerId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "seller_id", nullable = false)
  private SellerProfileEntity sellerProfile;

  @MapsId("userId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private UserEntity user;

  @Enumerated(EnumType.STRING)
  @Column(name = "member_role", length = 24, nullable = false)
  private MembershipRole memberRole;

  @Enumerated(EnumType.STRING)
  @Column(name = "membership_status", length = 24, nullable = false)
  private MembershipStatus membershipStatus = MembershipStatus.ACTIVE;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "invited_by_user_id")
  private UserEntity invitedBy;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  public SellerMembershipEntity() {}

  public SellerMembershipId getId() {
    return id;
  }

  public void setId(SellerMembershipId id) {
    this.id = id;
  }

  public SellerProfileEntity getSellerProfile() {
    return sellerProfile;
  }

  public void setSellerProfile(SellerProfileEntity sellerProfile) {
    this.sellerProfile = sellerProfile;
  }

  public UserEntity getUser() {
    return user;
  }

  public void setUser(UserEntity user) {
    this.user = user;
  }

  public MembershipRole getMemberRole() {
    return memberRole;
  }

  public void setMemberRole(MembershipRole memberRole) {
    this.memberRole = memberRole;
  }

  public MembershipStatus getMembershipStatus() {
    return membershipStatus;
  }

  public void setMembershipStatus(MembershipStatus membershipStatus) {
    this.membershipStatus = membershipStatus;
  }

  public UUID getInvitedByUserId() {
    return invitedBy == null ? null : invitedBy.getId();
  }

  public UserEntity getInvitedBy() {
    return invitedBy;
  }

  public void setInvitedBy(UserEntity invitedBy) {
    this.invitedBy = invitedBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }
}
