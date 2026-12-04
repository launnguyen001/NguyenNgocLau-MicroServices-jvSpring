package com.example.user_service.entity;

import com.example.user_service.enums.AccountStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "users")
public class UserEntity {
  @Id
  @Column(name = "id", nullable = false)
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "email", length = 320)
  private String email;

  @Column(name = "phone_e164", length = 16)
  private String phoneE164;

  @Enumerated(EnumType.STRING)
  @Column(name = "account_status", length = 24, nullable = false)
  private AccountStatus accountStatus = AccountStatus.ACTIVE;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @OneToOne(
      mappedBy = "user",
      fetch = FetchType.LAZY,
      cascade = CascadeType.ALL,
      orphanRemoval = true)
  private UserProfileEntity profile;

  @OneToOne(
      mappedBy = "user",
      fetch = FetchType.LAZY,
      cascade = CascadeType.ALL,
      orphanRemoval = true)
  private UserCredentialEntity credential;

  @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<UserAuthIdentityEntity> authIdentities = new ArrayList<>();

  @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<UserAddressEntity> addresses = new ArrayList<>();

  @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<UserRoleEntity> userRoles = new ArrayList<>();

  @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<SellerMembershipEntity> sellerMemberships = new ArrayList<>();

  public UserEntity() {}

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getPhoneE164() {
    return phoneE164;
  }

  public void setPhoneE164(String phoneE164) {
    this.phoneE164 = phoneE164;
  }

  public AccountStatus getAccountStatus() {
    return accountStatus;
  }

  public void setAccountStatus(AccountStatus accountStatus) {
    this.accountStatus = accountStatus;
  }

  public UserProfileEntity getProfile() {
    return profile;
  }

  public void setProfile(UserProfileEntity profile) {
    this.profile = profile;
  }

  public UserCredentialEntity getCredential() {
    return credential;
  }

  public void setCredential(UserCredentialEntity credential) {
    this.credential = credential;
  }

  public List<UserAuthIdentityEntity> getAuthIdentities() {
    return authIdentities;
  }

  public List<UserAddressEntity> getAddresses() {
    return addresses;
  }

  public List<UserRoleEntity> getUserRoles() {
    return userRoles;
  }

  public List<SellerMembershipEntity> getSellerMemberships() {
    return sellerMemberships;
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
