package com.example.user_service.entity;

import com.example.user_service.enums.PayoutVerificationStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "seller_payout_accounts")
public class SellerPayoutAccountEntity {

  @Id
  @Column(name = "id", nullable = false)
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "seller_id", nullable = false)
  private SellerProfileEntity sellerProfile;

  @Column(name = "provider_code", length = 32, nullable = false)
  private String providerCode;

  @Column(name = "account_holder_name", length = 160, nullable = false)
  private String accountHolderName;

  @Column(
    name = "account_reference_ciphertext",
    nullable = false,
    columnDefinition = "text"
  )
  private String accountReferenceCiphertext;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "account_reference_last4", length = 4)
  private String accountReferenceLast4;

  @Column(name = "encryption_key_version", length = 80, nullable = false)
  private String encryptionKeyVersion;

  @Enumerated(EnumType.STRING)
  @Column(name = "verification_status", length = 24, nullable = false)
  private PayoutVerificationStatus verificationStatus =
    PayoutVerificationStatus.PENDING;

  @Column(name = "verification_note", columnDefinition = "text")
  private String verificationNote;

  @Column(name = "reviewed_at")
  private Instant reviewedAt;

  @Column(name = "reviewed_by")
  private UUID reviewedBy;

  @Column(name = "is_default", nullable = false)
  private Boolean defaultAccount = false;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public SellerPayoutAccountEntity() {}

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  public UUID getSellerId() {
    return sellerProfile == null ? null : sellerProfile.getId();
  }

  public SellerProfileEntity getSellerProfile() {
    return sellerProfile;
  }

  public void setSellerProfile(SellerProfileEntity sellerProfile) {
    this.sellerProfile = sellerProfile;
  }

  public String getProviderCode() {
    return providerCode;
  }

  public void setProviderCode(String providerCode) {
    this.providerCode = providerCode;
  }

  public String getAccountHolderName() {
    return accountHolderName;
  }

  public void setAccountHolderName(String accountHolderName) {
    this.accountHolderName = accountHolderName;
  }

  public String getAccountReferenceCiphertext() {
    return accountReferenceCiphertext;
  }

  public void setAccountReferenceCiphertext(String accountReferenceCiphertext) {
    this.accountReferenceCiphertext = accountReferenceCiphertext;
  }

  public String getAccountReferenceLast4() {
    return accountReferenceLast4;
  }

  public void setAccountReferenceLast4(String accountReferenceLast4) {
    this.accountReferenceLast4 = accountReferenceLast4;
  }

  public String getEncryptionKeyVersion() {
    return encryptionKeyVersion;
  }

  public void setEncryptionKeyVersion(String encryptionKeyVersion) {
    this.encryptionKeyVersion = encryptionKeyVersion;
  }

  public PayoutVerificationStatus getVerificationStatus() {
    return verificationStatus;
  }

  public void setVerificationStatus(
    PayoutVerificationStatus verificationStatus
  ) {
    this.verificationStatus = verificationStatus;
  }

  public String getVerificationNote() { return verificationNote; }
  public void setVerificationNote(String verificationNote) { this.verificationNote = verificationNote; }
  public Instant getReviewedAt() { return reviewedAt; }
  public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
  public UUID getReviewedBy() { return reviewedBy; }
  public void setReviewedBy(UUID reviewedBy) { this.reviewedBy = reviewedBy; }

  public Boolean getDefaultAccount() {
    return defaultAccount;
  }

  public void setDefaultAccount(Boolean defaultAccount) {
    this.defaultAccount = defaultAccount;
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
}
