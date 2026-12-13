package com.example.user_service.entity;

import com.example.user_service.enums.SellerAccountStatus;
import com.example.user_service.enums.SellerVerificationStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "seller_profiles")
public class SellerProfileEntity {

  @Id
  @Column(name = "id", nullable = false)
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "slug", length = 100, nullable = false)
  private String slug;

  @Column(name = "display_name", length = 160, nullable = false)
  private String displayName;

  @Column(name = "legal_name", length = 200)
  private String legalName;

  @Enumerated(EnumType.STRING)
  @Column(name = "verification_status", length = 24, nullable = false)
  private SellerVerificationStatus verificationStatus =
    SellerVerificationStatus.DRAFT;

  @Enumerated(EnumType.STRING)
  @Column(name = "account_status", length = 24, nullable = false)
  private SellerAccountStatus accountStatus = SellerAccountStatus.PENDING;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @OneToMany(
    mappedBy = "sellerProfile",
    cascade = CascadeType.ALL,
    orphanRemoval = true
  )
  private List<SellerMembershipEntity> memberships = new ArrayList<>();

  @OneToMany(
    mappedBy = "sellerProfile",
    cascade = CascadeType.ALL,
    orphanRemoval = true
  )
  private List<SellerAddressEntity> addresses = new ArrayList<>();

  @OneToMany(
    mappedBy = "sellerProfile",
    cascade = CascadeType.ALL,
    orphanRemoval = true
  )
  private List<SellerPayoutAccountEntity> payoutAccounts = new ArrayList<>();

  public SellerProfileEntity() {}

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  public String getSlug() {
    return slug;
  }

  public void setSlug(String slug) {
    this.slug = slug;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public String getLegalName() {
    return legalName;
  }

  public void setLegalName(String legalName) {
    this.legalName = legalName;
  }

  public SellerVerificationStatus getVerificationStatus() {
    return verificationStatus;
  }

  public void setVerificationStatus(
    SellerVerificationStatus verificationStatus
  ) {
    this.verificationStatus = verificationStatus;
  }

  public SellerAccountStatus getAccountStatus() {
    return accountStatus;
  }

  public void setAccountStatus(SellerAccountStatus accountStatus) {
    this.accountStatus = accountStatus;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }

  public List<SellerMembershipEntity> getMemberships() {
    return memberships;
  }

  public List<SellerAddressEntity> getAddresses() {
    return addresses;
  }

  public List<SellerPayoutAccountEntity> getPayoutAccounts() {
    return payoutAccounts;
  }
}
