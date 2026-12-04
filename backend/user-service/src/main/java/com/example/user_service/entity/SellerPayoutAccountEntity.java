package com.example.user_service.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "seller_payout_accounts")
public class SellerPayoutAccountEntity {
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Column(name = "provider_code", length = 32, nullable = false)
    private String providerCode;

    @Column(name = "account_holder_name", length = 160, nullable = false)
    private String accountHolderName;

    @Column(name = "account_reference_ciphertext", nullable = false)
    private String accountReferenceCiphertext;

    @Column(name = "account_reference_last4", length = 4)
    private String accountReferenceLast4;

    @Column(name = "encryption_key_version", length = 80, nullable = false)
    private String encryptionKeyVersion;

    @Column(name = "verification_status", length = 24, nullable = false)
    private String verificationStatus;

    @Column(name = "is_default", nullable = false)
    private Boolean defaultAccount = false;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SellerPayoutAccountEntity() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getSellerId() { return sellerId; }
    public void setSellerId(UUID sellerId) { this.sellerId = sellerId; }
    public String getProviderCode() { return providerCode; }
    public void setProviderCode(String providerCode) { this.providerCode = providerCode; }
    public String getAccountHolderName() { return accountHolderName; }
    public void setAccountHolderName(String accountHolderName) { this.accountHolderName = accountHolderName; }
    public String getAccountReferenceCiphertext() { return accountReferenceCiphertext; }
    public void setAccountReferenceCiphertext(String accountReferenceCiphertext) { this.accountReferenceCiphertext = accountReferenceCiphertext; }
    public String getAccountReferenceLast4() { return accountReferenceLast4; }
    public void setAccountReferenceLast4(String accountReferenceLast4) { this.accountReferenceLast4 = accountReferenceLast4; }
    public String getEncryptionKeyVersion() { return encryptionKeyVersion; }
    public void setEncryptionKeyVersion(String encryptionKeyVersion) { this.encryptionKeyVersion = encryptionKeyVersion; }
    public String getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(String verificationStatus) { this.verificationStatus = verificationStatus; }
    public Boolean getDefaultAccount() { return defaultAccount; }
    public void setDefaultAccount(Boolean defaultAccount) { this.defaultAccount = defaultAccount; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
